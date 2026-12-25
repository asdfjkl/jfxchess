/* JFXChess - A Chess Graphical User Interface
 * Copyright (C) 2020-2026 Dominik Klein
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU General Public License
 * as published by the Free Software Foundation; either version 2
 * of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program; if not, write to the Free Software
 * Foundation, Inc., 51 Franklin Street, Fifth Floor, Boston, MA  02110-1301, USA.
 */

package org.asdfjkl.jfxchess.lib;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

public class Scid5ChessDatabase implements ChessDatabase {

    private static final Scid5GameInfo[] EMPTY_SNAPSHOT = new Scid5GameInfo[0];
    private static final int PHASE1_MIN_CHUNK = 2048;
    private static final int PHASE2_MIN_CHUNK = 64;
    private static final int PHASE1_CANCEL_STRIDE = 256;
    private static final int PHASE2_CANCEL_STRIDE = 64;
    private static final int PHASE1_PROGRESS_PCT = 30;
    private static final int HEADER_MIN_CHUNK = 5000;
    private static final int STORED_LINE_NONE = 0;
    private static final int STORED_LINE_NO_MATCH = -2;
    private static final int NO_INDEX_HINT = -1;
    private static final String DEFAULT_RESULT = "*";
    private static final int COMPUTED_FLAGS_MASK =
            Scid5GameInfo.FLAG_CUSTOM_START
                    | Scid5GameInfo.FLAG_PROMO
                    | Scid5GameInfo.FLAG_UNDER_PROMO;

    private static final AtomicInteger WORKER_SEQ = new AtomicInteger(1);
    private static volatile ExecutorService sharedSearchPool;

    private Path basePath;
    private Path si5Path;
    private Path sn5Path;
    private Path sg5Path;
    private boolean open;

    private final ArrayList<Scid5GameInfo> allEntries = new ArrayList<>();
    private final ArrayList<Scid5GameInfo> entries = new ArrayList<>();
    private volatile Scid5GameInfo[] entriesSnapshot = EMPTY_SNAPSHOT;
    private final ArrayList<GameInfo> searchResults = new ArrayList<>();
    private boolean searchActive;
    private boolean includeDeleted = false;

    private Scid5Namebase namebase = new Scid5Namebase();
    private final List<ChessDatabaseListener> listeners = new ArrayList<>();
    private long revision;

    public Scid5ChessDatabase() {
    }

    public Scid5ChessDatabase(String filename) throws IOException {
        open(filename);
    }

    private Path resolveBasePath(String filename) {
        Objects.requireNonNull(filename, "filename");
        Path p = Path.of(filename).toAbsolutePath().normalize();
        String name = p.getFileName().toString();
        String lower = name.toLowerCase();
        if (lower.endsWith(".si5") || lower.endsWith(".sn5") || lower.endsWith(".sg5")) {
            String baseName = name.substring(0, name.length() - 4);
            Path parent = p.getParent();
            return (parent != null) ? parent.resolve(baseName) : Path.of(baseName);
        }
        return p;
    }

    @Override
    public void open(String filename) throws IOException {
        Path base = resolveBasePath(filename);
        Path si5 = Path.of(base + ".si5");
        Path sn5 = Path.of(base + ".sn5");
        Path sg5 = Path.of(base + ".sg5");

        if (!Files.exists(si5)) {
            throw new FileNotFoundException("SCID5 index file not found: " + si5);
        }

        this.basePath = base;
        this.si5Path = si5;
        this.sn5Path = sn5;
        this.sg5Path = sg5;
        this.open = true;

        this.allEntries.clear();
        this.entries.clear();
        this.entriesSnapshot = EMPTY_SNAPSHOT;
        this.searchResults.clear();
        this.searchActive = false;
        this.namebase.clear();
        this.revision = 0;

        publish(new ChessDatabaseEvent(ChessDatabaseEvent.Type.DATABASE_OPENED, this, revision, null));
    }

    @Override
    public void createNew(String filename) throws IOException {
        Path base = resolveBasePath(filename);
        Path parent = base.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        Path si5 = Path.of(base + ".si5");
        Path sn5 = Path.of(base + ".sn5");
        Path sg5 = Path.of(base + ".sg5");

        Files.write(si5, new byte[0], StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        Files.write(sn5, new byte[0], StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        Files.write(sg5, new byte[0], StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);

        this.basePath = base;
        this.si5Path = si5;
        this.sn5Path = sn5;
        this.sg5Path = sg5;
        this.open = true;

        this.allEntries.clear();
        this.entries.clear();
        this.entriesSnapshot = EMPTY_SNAPSHOT;
        this.searchResults.clear();
        this.searchActive = false;
        this.namebase.clear();
        this.revision = 0;

        publish(new ChessDatabaseEvent(ChessDatabaseEvent.Type.DATABASE_OPENED, this, revision, null));
    }

    @Override
    public void close() throws IOException {
        this.open = false;
        this.allEntries.clear();
        this.entries.clear();
        this.entriesSnapshot = EMPTY_SNAPSHOT;
        this.searchResults.clear();
        this.searchActive = false;
        this.namebase.clear();
    }

    @Override
    public boolean isOpen() {
        return open;
    }

    @Override
    public String getFilename() {
        return si5Path == null ? "" : si5Path.toString();
    }

    @Override
    public Path getPath() {
        return si5Path;
    }

    public Path getBasePath() {
        return basePath;
    }

    public Path getSi5Path() {
        return si5Path;
    }

    public Path getSn5Path() {
        return sn5Path;
    }

    public Path getSg5Path() {
        return sg5Path;
    }

    public Scid5Namebase getNamebase() {
        return namebase;
    }

    @Override
    public void scanGames() {
        scanGames(null);
    }

    @Override
    public void scanGames(ProgressListener listener) {
        if (!open || si5Path == null || isCancelled(listener)) {
            return;
        }
        try {
            // Stage namebase and entries locally so cancelled scans leave live state intact.
            Scid5Namebase scannedNamebase = new Scid5Namebase();
            if (sn5Path != null && Files.exists(sn5Path)) {
                scannedNamebase.read(sn5Path);
            }
            if (isCancelled(listener)) {
                return;
            }
            ArrayList<Scid5GameInfo> scanned = Scid5Index.readAll(si5Path, scannedNamebase, listener);
            if (isCancelled(listener)) {
                return;
            }
            ArrayList<Scid5GameInfo> activeEntries = new ArrayList<>(scanned.size());
            for (Scid5GameInfo info : scanned) {
                if (includeDeleted || !info.isDeleted()) {
                    activeEntries.add(info);
                }
            }
            this.namebase = scannedNamebase;
            allEntries.clear();
            allEntries.ensureCapacity(scanned.size());
            allEntries.addAll(scanned);
            entries.clear();
            entries.ensureCapacity(activeEntries.size());
            entries.addAll(activeEntries);
            refreshSnapshot();
            revision++;
            publish(new ChessDatabaseEvent(ChessDatabaseEvent.Type.INDEX_REBUILT, this, revision, null));
        } catch (IOException e) {
            throw new RuntimeException("Failed to scan SCID5 games: " + e.getMessage(), e);
        }
    }

    public void setIncludeDeleted(boolean include) {
        if (this.includeDeleted != include) {
            this.includeDeleted = include;
            entries.clear();
            for (Scid5GameInfo info : allEntries) {
                if (includeDeleted || !info.isDeleted()) {
                    entries.add(info);
                }
            }
            refreshSnapshot();
        }
    }

    public boolean isIncludeDeleted() {
        return includeDeleted;
    }

    public ArrayList<GameInfo> getAllEntries() {
        return new ArrayList<>(allEntries);
    }

    @Override
    public ArrayList<GameInfo> getIndex() {
        return new ArrayList<>(entries);
    }

    @Override
    public ArrayList<GameInfo> getSearchResults() {
        return new ArrayList<>(searchResults);
    }

    @Override
    public boolean isSearchActive() {
        return searchActive;
    }

    @Override
    public void resetSearch() {
        searchResults.clear();
        searchActive = false;
    }

    @Override
    public Game loadGame(GameInfo info) throws IOException {
        if (!open) {
            throw new IOException("SCID5 database is not open");
        }
        if (info == null) {
            throw new IllegalArgumentException("GameInfo cannot be null");
        }
        // Resolve the canonical live entry so stale caller copies cannot read old offsets.
        Scid5GameInfo scidInfo = findEntryById(info.getId());
        if (scidInfo == null) {
            throw new IOException("Game not found in database: " + info.getId());
        }

        if (scidInfo.isModified() && scidInfo.getModifiedGame() != null) {
            return scidInfo.getModifiedGame();
        }

        if (sg5Path == null || !Files.exists(sg5Path)) {
            throw new IOException("SCID5 game data file (.sg5) not found: " + sg5Path);
        }

        long offset = scidInfo.getSg5Offset();
        int length = scidInfo.getSg5Length();
        byte[] blob = new byte[length];

        try (RandomAccessFile raf = new RandomAccessFile(sg5Path.toFile(), "r")) {
            raf.seek(offset);
            raf.readFully(blob);
        }

        return Scid5MoveDecoder.decode(blob, 0, length, scidInfo);
    }

    // Reuse one .sg5 file handle and scratch buffer across the batch.
    @Override
    public void forEachGame(List<GameInfo> games,
                            GameVisitor visitor,
                            ProgressListener listener) throws IOException {
        Objects.requireNonNull(games, "games");
        Objects.requireNonNull(visitor, "visitor");
        if (!open) {
            throw new IOException("SCID5 database is not open");
        }
        int total = games.size();
        if (total == 0) {
            if (listener != null) {
                listener.onProgress(100);
            }
            return;
        }
        if (sg5Path == null || !Files.exists(sg5Path)) {
            throw new IOException("SCID5 game data file (.sg5) not found: " + sg5Path);
        }

        byte[] scratch = new byte[4096];
        int lastPct = -1;
        try (RandomAccessFile raf = new RandomAccessFile(sg5Path.toFile(), "r")) {
            for (int i = 0; i < total; i++) {
                if (listener != null && listener.isCancelled()) {
                    return;
                }
                GameInfo info = games.get(i);
                Scid5GameInfo scidInfo = (info != null) ? findEntryById(info.getId()) : null;
                if (scidInfo == null) {
                    throw new IOException("Game not found in database: "
                            + (info != null ? info.getId() : null));
                }

                Game game;
                if (scidInfo.isModified() && scidInfo.getModifiedGame() != null) {
                    game = scidInfo.getModifiedGame();
                } else {
                    int length = scidInfo.getSg5Length();
                    if (length > scratch.length) {
                        scratch = new byte[length];
                    }
                    raf.seek(scidInfo.getSg5Offset());
                    raf.readFully(scratch, 0, length);
                    game = Scid5MoveDecoder.decode(scratch, 0, length, scidInfo);
                }

                visitor.visit(scidInfo, game);
                if (listener != null) {
                    int pct = (int) (((long) (i + 1) * 100) / total);
                    if (pct != lastPct) {
                        lastPct = pct;
                        listener.onProgress(pct);
                    }
                }
            }
        }
    }

    // Fast single-threaded opening sweep reusing Scid5BlockReader and Scid5FastBookScanner.
    @Override
    public int forEachOpeningMove(List<GameInfo> games,
                                  int maxPlies,
                                  OpeningMoveVisitor visitor,
                                  ProgressListener listener) throws IOException {
        Objects.requireNonNull(games, "games");
        Objects.requireNonNull(visitor, "visitor");
        if (!open) {
            throw new IOException("SCID5 database is not open");
        }

        int total = games.size();
        if (total == 0) {
            if (listener != null) {
                listener.onProgress(100);
            }
            return 0;
        }
        if (sg5Path == null || !Files.exists(sg5Path)) {
            throw new IOException("SCID5 game data file (.sg5) not found: " + sg5Path);
        }

        long sg5Size = Files.size(sg5Path);
        Scid5BlockReader.ReadMode readMode = Scid5BlockReader.chooseMode(sg5Size, total);
        Scid5FastBookScanner scanner = new Scid5FastBookScanner();
        int processed = 0;
        int lastPct = -1;

        try (FileChannel channel = FileChannel.open(sg5Path, StandardOpenOption.READ)) {
            Scid5BlockReader reader = new Scid5BlockReader(channel, readMode);

            for (int i = 0; i < total; i++) {
                if ((i % PHASE1_CANCEL_STRIDE) == 0 && isCancelled(listener)) {
                    return processed;
                }

                GameInfo info = games.get(i);
                Scid5GameInfo scidInfo = (info != null) ? findEntryById(info.getId()) : null;
                if (scidInfo == null) {
                    throw new IOException("Game not found in database: "
                            + (info != null ? info.getId() : null));
                }

                scanner.scanGame(reader, scidInfo, maxPlies, visitor);
                processed++;

                if (listener != null && ((i % PHASE1_CANCEL_STRIDE) == 0 || i == total - 1)) {
                    int pct = (int) (((long) processed * 100L) / total);
                    if (pct != lastPct) {
                        lastPct = pct;
                        listener.onProgress(pct);
                    }
                }
            }
        }

        return processed;
    }

    private Scid5GameInfo findEntryById(UUID id) {
        if (id == null) {
            return null;
        }

        // Fast O(1) lookup for canonical SCID5 UUIDs encoded as (0, gameNumber).
        long lsb = id.getLeastSignificantBits();
        if (id.getMostSignificantBits() == 0L && lsb >= 0L && lsb < allEntries.size()) {
            Scid5GameInfo candidate = allEntries.get((int) lsb);
            if (candidate != null && id.equals(candidate.getId())) {
                return candidate;
            }
        }

        for (Scid5GameInfo entry : allEntries) {
            if (id.equals(entry.getId())) {
                return entry;
            }
        }
        return null;
    }

    private static void validateSg5Size(int dataSize) throws IOException {
        if (dataSize < 0 || dataSize > Scid5Index.MAX_SG5_GAME_SIZE) {
            throw new IOException("SCID5 game size (" + dataSize
                    + " bytes) exceeds 17-bit limit of "
                    + Scid5Index.MAX_SG5_GAME_SIZE + " bytes");
        }
    }

    @Override
    public GameInfo appendGame(Game game) throws IOException {
        Objects.requireNonNull(game, "game");
        Scid5EncodeResult enc = Scid5MoveEncoder.encode(game);
        return appendEncodedGame(game.getPgnHeaders(), enc);
    }

    public GameInfo appendEncodedGame(Map<String, String> headers, Scid5EncodeResult enc) throws IOException {
        if (!open) {
            throw new IOException("SCID5 database is not open");
        }
        Objects.requireNonNull(enc, "enc");
        validateSg5Size(enc.dataSize);
        if (headers == null) {
            headers = Collections.emptyMap();
        }

        // 1. Resolve names in namebase and append to .sn5 if new
        String white = Objects.toString(headers.get("White"), "");
        String black = Objects.toString(headers.get("Black"), "");
        String event = Objects.toString(headers.get("Event"), "");
        String site = Objects.toString(headers.get("Site"), "");
        String round = Objects.toString(headers.get("Round"), "");
        String date = headers.get("Date");
        String eventDate = headers.get("EventDate");
        String result = headers.get("Result");
        String eco = headers.get("ECO");
        String whiteElo = headers.get("WhiteElo");
        String blackElo = headers.get("BlackElo");

        int whiteId = namebase.findOrAdd(sn5Path, white, Scid5Namebase.NAME_PLAYER);
        int blackId = namebase.findOrAdd(sn5Path, black, Scid5Namebase.NAME_PLAYER);
        int eventId = namebase.findOrAdd(sn5Path, event, Scid5Namebase.NAME_EVENT);
        int siteId = namebase.findOrAdd(sn5Path, site, Scid5Namebase.NAME_SITE);
        int roundId = namebase.findOrAdd(sn5Path, round, Scid5Namebase.NAME_ROUND);

        // 2. Write encoded game moves, tags, variations, and comments to .sg5 blob
        byte[] blob = enc.data;
        int dataSize = enc.dataSize;

        // 3. Determine .sg5 offset respecting 128 KB block boundaries
        long currentOffset = Files.exists(sg5Path) ? Files.size(sg5Path) : 0;
        long currentBlock = currentOffset / 131072L;
        long endBlock = (currentOffset + dataSize - 1) / 131072L;
        long actualOffset = currentOffset;

        if (endBlock != currentBlock) {
            long nextBlockOffset = (currentBlock + 1) * 131072L;
            int pad = (int) (nextBlockOffset - currentOffset);
            byte[] padBytes = new byte[pad];
            Files.write(sg5Path, padBytes, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            actualOffset = nextBlockOffset;
        }

        Files.write(sg5Path, Arrays.copyOf(blob, dataSize), StandardOpenOption.CREATE, StandardOpenOption.APPEND);

        // 4. Construct Scid5GameInfo record
        int newGameNumber = allEntries.size();
        Scid5GameInfo info = new Scid5GameInfo(newGameNumber);
        info.setSg5Offset(actualOffset);
        info.setSg5Length(dataSize);

        info.setWhiteId(whiteId);
        info.setWhite(white);
        info.setBlackId(blackId);
        info.setBlack(black);
        info.setEventId(eventId);
        info.setEvent(event);
        info.setSiteId(siteId);
        info.setSite(site);
        info.setRoundId(roundId);
        info.setRound(round);

        info.setWhiteEloVal(parseElo(whiteElo));
        info.setBlackEloVal(parseElo(blackElo));
        info.setGameDatePacked(Scid5GameInfo.encodeDate(date));
        info.setEventDatePacked(Scid5GameInfo.encodeDate(eventDate));

        info.setResult(result != null ? result : "*");
        info.setEcoCode(Scid5GameInfo.encodeEco(eco));

        info.setHalfMoves(enc.halfMoves);
        info.setFlags(enc.flags);
        info.setCommentRating(enc.commentRating);
        info.setVariationRating(enc.variationRating);
        info.setNagRating(enc.nagRating);
        info.setFinalMatSig(enc.finalMatSig);
        info.setHomePawnCount(enc.homePawnCount);
        info.setHomePawnData(enc.homePawnData);
        info.markValid();

        // 5. Append 56-byte record to .si5
        Scid5Index.appendEntry(si5Path, info);

        // 6. Update in-memory collections
        allEntries.add(info);
        entries.add(info);
        refreshSnapshot();
        revision++;

        publish(new ChessDatabaseEvent(ChessDatabaseEvent.Type.GAME_APPENDED, this, revision, List.of(info)));
        return info;
    }

    public void importPgn(Path pgnPath, ProgressListener listener) throws IOException {
        Objects.requireNonNull(pgnPath, "pgnPath");
        if (!open) {
            throw new IOException("SCID5 database is not open");
        }
        File file = pgnPath.toFile();
        long fileSize = file.length();
        PgnReader reader = new PgnReader();
        Scid5MoveEncoder.Scid5StreamEncoder encoder = new Scid5MoveEncoder.Scid5StreamEncoder();

        try (PgnByteLexer lexer = new PgnByteLexer(file)) {
            long gamesCount = 0;
            while (true) {
                if (listener != null && listener.isCancelled()) {
                    break;
                }
                encoder.reset();
                boolean read = reader.scanGame(lexer, encoder);
                if (!read) {
                    break;
                }
                appendEncodedGame(encoder.getHeaders(), encoder.getResult());
                gamesCount++;
                if (listener != null && fileSize > 0 && gamesCount % 100 == 0) {
                    int percent = (int) (lexer.getOffset() * 100 / fileSize);
                    listener.onProgress(percent);
                }
            }
        }
    }

    @Override
    public void importGames(ChessDatabase sourceDatabase, List<GameInfo> gamesToImport, ProgressListener listener) throws IOException {
        Objects.requireNonNull(sourceDatabase, "sourceDatabase");
        Objects.requireNonNull(gamesToImport, "gamesToImport");
        if (!open) {
            throw new IOException("SCID5 database is not open");
        }
        if (gamesToImport.isEmpty()) {
            if (listener != null) {
                listener.onProgress(100);
            }
            return;
        }

        int total = gamesToImport.size();
        ArrayList<GameInfo> importedEntries = new ArrayList<>(total);
        long currentSg5Offset;
        if (Files.exists(sg5Path)) {
            currentSg5Offset = Files.size(sg5Path);
        } else {
            currentSg5Offset = 0;
        }

        try (OutputStream sn5FileOut = Files.newOutputStream(sn5Path, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
             BufferedOutputStream sn5Out = new BufferedOutputStream(sn5FileOut, 65536);
             OutputStream sg5FileOut = Files.newOutputStream(sg5Path, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
             BufferedOutputStream sg5Out = new BufferedOutputStream(sg5FileOut, 65536);
             OutputStream si5FileOut = Files.newOutputStream(si5Path, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
             BufferedOutputStream si5Out = new BufferedOutputStream(si5FileOut, 65536)) {

            if (sourceDatabase instanceof PgnChessDatabase pgnSource) {
                Path sourcePath = pgnSource.getPath();
                if (sourcePath == null || !pgnSource.isOpen()) {
                    throw new IOException("Source PGN database is not open");
                }
                PgnReader reader = new PgnReader();
                Scid5MoveEncoder.Scid5StreamEncoder encoder = new Scid5MoveEncoder.Scid5StreamEncoder();
                try (PgnByteLexer lexer = new PgnByteLexer(sourcePath.toFile())) {
                    for (int i = 0; i < total; i++) {
                        if (listener != null && listener.isCancelled()) {
                            break;
                        }
                        GameInfo info = gamesToImport.get(i);
                        if (info instanceof PgnGameInfo pgnInfo) {
                            lexer.seek(pgnInfo.getOffset());
                            encoder.reset();
                            boolean read = reader.scanGame(lexer, encoder);
                            if (read && encoder.getResult() != null) {
                                currentSg5Offset = appendEncodedToStreams(
                                        encoder.getHeaders(),
                                        encoder.getResult(),
                                        currentSg5Offset,
                                        sn5Out,
                                        sg5Out,
                                        si5Out,
                                        importedEntries
                                );
                            }
                        } else {
                            Game g = sourceDatabase.loadGame(info);
                            if (g != null) {
                                Scid5EncodeResult enc = Scid5MoveEncoder.encode(g);
                                currentSg5Offset = appendEncodedToStreams(
                                        g.getPgnHeaders(),
                                        enc,
                                        currentSg5Offset,
                                        sn5Out,
                                        sg5Out,
                                        si5Out,
                                        importedEntries
                                );
                            }
                        }
                        if (listener != null && (i % 50 == 0 || i == total - 1)) {
                            int percent = (int) (((long) (i + 1) * 100) / total);
                            listener.onProgress(percent);
                        }
                    }
                }
            } else if (sourceDatabase instanceof Scid5ChessDatabase scidSource) {
                Path srcSg5 = scidSource.getSg5Path();
                if (srcSg5 == null || !scidSource.isOpen() || !Files.exists(srcSg5)) {
                    throw new IOException("Source SCID5 database is not open");
                }
                try (RandomAccessFile srcRaf = new RandomAccessFile(srcSg5.toFile(), "r")) {
                    for (int i = 0; i < total; i++) {
                        if (listener != null && listener.isCancelled()) {
                            break;
                        }
                        GameInfo info = gamesToImport.get(i);
                        Scid5GameInfo srcInfo = (info != null)
                                ? scidSource.findEntryById(info.getId())
                                : null;
                        if (srcInfo != null && !srcInfo.isModified()) {
                            int dataSize = srcInfo.getSg5Length();
                            validateSg5Size(dataSize);
                            byte[] blob = new byte[dataSize];
                            srcRaf.seek(srcInfo.getSg5Offset());
                            srcRaf.readFully(blob);

                            int whiteId = namebase.findOrAdd(sn5Out, srcInfo.getWhite(), Scid5Namebase.NAME_PLAYER);
                            int blackId = namebase.findOrAdd(sn5Out, srcInfo.getBlack(), Scid5Namebase.NAME_PLAYER);
                            int eventId = namebase.findOrAdd(sn5Out, srcInfo.getEvent(), Scid5Namebase.NAME_EVENT);
                            int siteId = namebase.findOrAdd(sn5Out, srcInfo.getSite(), Scid5Namebase.NAME_SITE);
                            int roundId = namebase.findOrAdd(sn5Out, srcInfo.getRound(), Scid5Namebase.NAME_ROUND);

                            long currentBlock = currentSg5Offset / 131072L;
                            long endBlock = (currentSg5Offset + dataSize - 1) / 131072L;
                            long actualOffset = currentSg5Offset;
                            if (endBlock != currentBlock) {
                                long nextBlockOffset = (currentBlock + 1) * 131072L;
                                int pad = (int) (nextBlockOffset - currentSg5Offset);
                                byte[] padBytes = new byte[pad];
                                sg5Out.write(padBytes);
                                actualOffset = nextBlockOffset;
                            }
                            sg5Out.write(blob, 0, dataSize);
                            currentSg5Offset = actualOffset + dataSize;

                            int newGameNumber = allEntries.size();
                            Scid5GameInfo newInfo = new Scid5GameInfo(newGameNumber);
                            newInfo.setSg5Offset(actualOffset);
                            newInfo.setSg5Length(dataSize);
                            newInfo.setWhiteId(whiteId);
                            newInfo.setWhite(srcInfo.getWhite());
                            newInfo.setBlackId(blackId);
                            newInfo.setBlack(srcInfo.getBlack());
                            newInfo.setEventId(eventId);
                            newInfo.setEvent(srcInfo.getEvent());
                            newInfo.setSiteId(siteId);
                            newInfo.setSite(srcInfo.getSite());
                            newInfo.setRoundId(roundId);
                            newInfo.setRound(srcInfo.getRound());
                            newInfo.setWhiteEloVal(srcInfo.getWhiteEloVal());
                            newInfo.setBlackEloVal(srcInfo.getBlackEloVal());
                            newInfo.setGameDatePacked(srcInfo.getGameDatePacked());
                            newInfo.setEventDatePacked(srcInfo.getEventDatePacked());
                            newInfo.setResult(srcInfo.getResult());
                            newInfo.setEcoCode(srcInfo.getEcoCode());
                            newInfo.setHalfMoves(srcInfo.getHalfMoves());
                            // Clear FLAG_DELETE so imported games remain live when reopened.
                            newInfo.setFlags(srcInfo.getFlags() & ~Scid5GameInfo.FLAG_DELETE);
                            newInfo.setCommentRating(srcInfo.getCommentRating());
                            newInfo.setVariationRating(srcInfo.getVariationRating());
                            newInfo.setNagRating(srcInfo.getNagRating());
                            newInfo.setFinalMatSig(srcInfo.getFinalMatSig());
                            newInfo.setStoredLineCode(srcInfo.getStoredLineCode());
                            newInfo.setHomePawnCount(srcInfo.getHomePawnCount());
                            newInfo.setHomePawnDataPacked(srcInfo.getHomePawnDataPacked());
                            newInfo.setWhiteRatingType(srcInfo.getWhiteRatingType());
                            newInfo.setBlackRatingType(srcInfo.getBlackRatingType());
                            newInfo.setVariant(srcInfo.getVariant());
                            newInfo.markValid();

                            byte[] indexBytes = Scid5Index.encodeEntryToBytes(newInfo);
                            si5Out.write(indexBytes);

                            allEntries.add(newInfo);
                            entries.add(newInfo);
                            importedEntries.add(newInfo);
                        } else {
                            Game g = sourceDatabase.loadGame(info);
                            if (g != null) {
                                Scid5EncodeResult enc = Scid5MoveEncoder.encode(g);
                                currentSg5Offset = appendEncodedToStreams(
                                        g.getPgnHeaders(),
                                        enc,
                                        currentSg5Offset,
                                        sn5Out,
                                        sg5Out,
                                        si5Out,
                                        importedEntries
                                );
                            }
                        }
                        if (listener != null && (i % 50 == 0 || i == total - 1)) {
                            int percent = (int) (((long) (i + 1) * 100) / total);
                            listener.onProgress(percent);
                        }
                    }
                }
            } else {
                for (int i = 0; i < total; i++) {
                    if (listener != null && listener.isCancelled()) {
                        break;
                    }
                    GameInfo info = gamesToImport.get(i);
                    Game g = sourceDatabase.loadGame(info);
                    if (g != null) {
                        Scid5EncodeResult enc = Scid5MoveEncoder.encode(g);
                        currentSg5Offset = appendEncodedToStreams(
                                g.getPgnHeaders(),
                                enc,
                                currentSg5Offset,
                                sn5Out,
                                sg5Out,
                                si5Out,
                                importedEntries
                        );
                    }
                    if (listener != null && (i % 50 == 0 || i == total - 1)) {
                        int percent = (int) (((long) (i + 1) * 100) / total);
                        listener.onProgress(percent);
                    }
                }
            }

            sn5Out.flush();
            sg5Out.flush();
            si5Out.flush();
        } finally {
            // Publish partial batch state whenever at least one imported game hit disk.
            if (!importedEntries.isEmpty()) {
                refreshSnapshot();
                revision++;
                publish(new ChessDatabaseEvent(ChessDatabaseEvent.Type.GAME_APPENDED, this, revision, importedEntries));
            }
        }
    }

    private long appendEncodedToStreams(Map<String, String> headers,
                                        Scid5EncodeResult enc,
                                        long currentSg5Offset,
                                        OutputStream sn5Out,
                                        OutputStream sg5Out,
                                        OutputStream si5Out,
                                        List<GameInfo> importedEntries) throws IOException {
        Objects.requireNonNull(enc, "enc");
        validateSg5Size(enc.dataSize);

        Map<String, String> safeHeaders;
        if (headers != null) {
            safeHeaders = headers;
        } else {
            safeHeaders = Collections.emptyMap();
        }

        String white = Objects.toString(safeHeaders.get("White"), "");
        String black = Objects.toString(safeHeaders.get("Black"), "");
        String event = Objects.toString(safeHeaders.get("Event"), "");
        String site = Objects.toString(safeHeaders.get("Site"), "");
        String round = Objects.toString(safeHeaders.get("Round"), "");
        String date = safeHeaders.get("Date");
        String eventDate = safeHeaders.get("EventDate");
        String result = safeHeaders.get("Result");
        String eco = safeHeaders.get("ECO");
        String whiteElo = safeHeaders.get("WhiteElo");
        String blackElo = safeHeaders.get("BlackElo");

        int whiteId = namebase.findOrAdd(sn5Out, white, Scid5Namebase.NAME_PLAYER);
        int blackId = namebase.findOrAdd(sn5Out, black, Scid5Namebase.NAME_PLAYER);
        int eventId = namebase.findOrAdd(sn5Out, event, Scid5Namebase.NAME_EVENT);
        int siteId = namebase.findOrAdd(sn5Out, site, Scid5Namebase.NAME_SITE);
        int roundId = namebase.findOrAdd(sn5Out, round, Scid5Namebase.NAME_ROUND);

        byte[] blob = enc.data;
        int dataSize = enc.dataSize;

        long currentBlock = currentSg5Offset / 131072L;
        long endBlock = (currentSg5Offset + dataSize - 1) / 131072L;
        long actualOffset = currentSg5Offset;

        if (endBlock != currentBlock) {
            long nextBlockOffset = (currentBlock + 1) * 131072L;
            int pad = (int) (nextBlockOffset - currentSg5Offset);
            byte[] padBytes = new byte[pad];
            sg5Out.write(padBytes);
            actualOffset = nextBlockOffset;
        }

        sg5Out.write(blob, 0, dataSize);

        int newGameNumber = allEntries.size();
        Scid5GameInfo info = new Scid5GameInfo(newGameNumber);
        info.setSg5Offset(actualOffset);
        info.setSg5Length(dataSize);

        info.setWhiteId(whiteId);
        info.setWhite(white);
        info.setBlackId(blackId);
        info.setBlack(black);
        info.setEventId(eventId);
        info.setEvent(event);
        info.setSiteId(siteId);
        info.setSite(site);
        info.setRoundId(roundId);
        info.setRound(round);

        info.setWhiteEloVal(parseElo(whiteElo));
        info.setBlackEloVal(parseElo(blackElo));
        info.setGameDatePacked(Scid5GameInfo.encodeDate(date));
        info.setEventDatePacked(Scid5GameInfo.encodeDate(eventDate));

        if (result != null) {
            info.setResult(result);
        } else {
            info.setResult("*");
        }
        info.setEcoCode(Scid5GameInfo.encodeEco(eco));

        info.setHalfMoves(enc.halfMoves);
        info.setFlags(enc.flags);
        info.setCommentRating(enc.commentRating);
        info.setVariationRating(enc.variationRating);
        info.setNagRating(enc.nagRating);
        info.setFinalMatSig(enc.finalMatSig);
        info.setHomePawnCount(enc.homePawnCount);
        info.setHomePawnData(enc.homePawnData);
        info.markValid();

        byte[] indexBytes = Scid5Index.encodeEntryToBytes(info);
        si5Out.write(indexBytes);

        allEntries.add(info);
        entries.add(info);
        importedEntries.add(info);

        return actualOffset + dataSize;
    }

    public GameInfo writeSingleGame(Game game) throws IOException {
        createNew(getFilename());
        return appendGame(game);
    }

    @Override
    public void replaceGame(Game newGame, GameInfo currentGameInfo) throws IOException {
        replaceGame(newGame, currentGameInfo, null);
    }

    @Override
    public void replaceGame(Game newGame, GameInfo currentGameInfo, ProgressListener listener) throws IOException {
        Objects.requireNonNull(newGame, "newGame");
        Objects.requireNonNull(currentGameInfo, "currentGameInfo");
        if (!open) {
            throw new IOException("SCID5 database is not open");
        }

        // Resolve the canonical live entry so stale handles cannot mutate detached copies.
        Scid5GameInfo target = findEntryById(currentGameInfo.getId());
        if (target == null) {
            throw new IllegalArgumentException("Game not found in database: " + currentGameInfo.getId());
        }

        // 1. Encode new game and enforce 17-bit .sg5 size limit before touching files
        Scid5EncodeResult enc = Scid5MoveEncoder.encode(newGame);
        byte[] blob = enc.data;
        int dataSize = enc.dataSize;
        validateSg5Size(dataSize);

        // 2. Resolve names in namebase
        String white = Objects.toString(newGame.getHeader("White"), "");
        String black = Objects.toString(newGame.getHeader("Black"), "");
        String event = Objects.toString(newGame.getHeader("Event"), "");
        String site = Objects.toString(newGame.getHeader("Site"), "");
        String round = Objects.toString(newGame.getHeader("Round"), "");
        String date = newGame.getHeader("Date");
        String eventDate = newGame.getHeader("EventDate");
        String result = newGame.getHeader("Result");
        String eco = newGame.getHeader("ECO");
        String whiteElo = newGame.getHeader("WhiteElo");
        String blackElo = newGame.getHeader("BlackElo");

        int whiteId = namebase.findOrAdd(sn5Path, white, Scid5Namebase.NAME_PLAYER);
        int blackId = namebase.findOrAdd(sn5Path, black, Scid5Namebase.NAME_PLAYER);
        int eventId = namebase.findOrAdd(sn5Path, event, Scid5Namebase.NAME_EVENT);
        int siteId = namebase.findOrAdd(sn5Path, site, Scid5Namebase.NAME_SITE);
        int roundId = namebase.findOrAdd(sn5Path, round, Scid5Namebase.NAME_ROUND);

        // 3. Write blob to .sg5: in-place if dataSize <= target.getSg5Length(), else append
        long actualOffset = target.getSg5Offset();
        if (dataSize <= target.getSg5Length()) {
            try (RandomAccessFile raf = new RandomAccessFile(sg5Path.toFile(), "rw")) {
                raf.seek(actualOffset);
                raf.write(blob, 0, dataSize);
            }
        } else {
            long currentOffset = Files.size(sg5Path);
            long currentBlock = currentOffset / 131072L;
            long endBlock = (currentOffset + dataSize - 1) / 131072L;
            actualOffset = currentOffset;

            if (endBlock != currentBlock) {
                long nextBlockOffset = (currentBlock + 1) * 131072L;
                int pad = (int) (nextBlockOffset - currentOffset);
                byte[] padBytes = new byte[pad];
                Files.write(sg5Path, padBytes, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                actualOffset = nextBlockOffset;
            }

            Files.write(sg5Path, Arrays.copyOf(blob, dataSize), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }

        // 4. Build an updated copy so concurrent searchSnapshot() threads never see partial writes
        int mergedFlags = (target.getFlags() & ~COMPUTED_FLAGS_MASK)
                | (enc.flags & COMPUTED_FLAGS_MASK);
        Scid5GameInfo updated = new Scid5GameInfo(target.getId());
        updated.setGameNumber(target.getGameNumber());
        updated.setSg5Offset(actualOffset);
        updated.setSg5Length(dataSize);

        updated.setWhiteId(whiteId);
        updated.setWhite(white);
        updated.setBlackId(blackId);
        updated.setBlack(black);
        updated.setEventId(eventId);
        updated.setEvent(event);
        updated.setSiteId(siteId);
        updated.setSite(site);
        updated.setRoundId(roundId);
        updated.setRound(round);
        updated.setVariant(target.getVariant());

        updated.setWhiteEloVal(parseElo(whiteElo));
        updated.setBlackEloVal(parseElo(blackElo));
        updated.setWhiteRatingType(target.getWhiteRatingType());
        updated.setBlackRatingType(target.getBlackRatingType());
        updated.setGameDatePacked(Scid5GameInfo.encodeDate(date));
        updated.setEventDatePacked(Scid5GameInfo.encodeDate(eventDate));

        updated.setResult(normalizeResult(result));
        updated.setEcoCode(Scid5GameInfo.encodeEco(eco));

        updated.setHalfMoves(enc.halfMoves);
        updated.setFlags(mergedFlags);
        updated.setCommentRating(enc.commentRating);
        updated.setVariationRating(enc.variationRating);
        updated.setNagRating(enc.nagRating);
        updated.setFinalMatSig(enc.finalMatSig);
        updated.setHomePawnCount(enc.homePawnCount);
        updated.setHomePawnData(enc.homePawnData);

        // Clear pre-indexed opening line code because replaced moves invalidate it.
        updated.setStoredLineCode(STORED_LINE_NONE);
        updated.markValid();

        // 5. Update .si5 record on disk before swapping live index references
        Scid5Index.updateEntry(si5Path, updated.getGameNumber(), updated);

        // 6. Swap updated copy into live lists and publish a fresh snapshot
        UUID targetId = target.getId();
        int gameIdx = target.getGameNumber();
        swapById(allEntries, gameIdx, targetId, updated);
        swapById(entries, gameIdx, targetId, updated);
        swapById(searchResults, NO_INDEX_HINT, targetId, updated);
        refreshSnapshot();

        // 7. Notify
        revision++;
        if (listener != null) {
            listener.onProgress(100);
        }
        publish(new ChessDatabaseEvent(ChessDatabaseEvent.Type.GAME_REPLACED, this, revision, List.of(updated)));
    }

    private static String normalizeResult(String result) {
        if (result == null || result.isBlank()) {
            return DEFAULT_RESULT;
        }
        return result.trim();
    }

    private static <T extends GameInfo> void swapById(List<T> list,
                                                      int hintIndex,
                                                      UUID id,
                                                      T replacement) {
        if (hintIndex >= 0 && hintIndex < list.size()) {
            T candidate = list.get(hintIndex);
            if (candidate != null && id.equals(candidate.getId())) {
                list.set(hintIndex, replacement);
                return;
            }
        }

        for (int i = 0; i < list.size(); i++) {
            T existing = list.get(i);
            if (existing != null && id.equals(existing.getId())) {
                list.set(i, replacement);
                return;
            }
        }
    }

    @Override
    public void deleteGame(GameInfo info) throws IOException {
        deleteGame(info, null);
    }

    @Override
    public void deleteGame(GameInfo info, ProgressListener listener) throws IOException {
        Objects.requireNonNull(info, "info");
        if (!open) {
            throw new IOException("SCID5 database is not open");
        }

        Scid5GameInfo target = findEntryById(info.getId());
        if (target == null) {
            throw new IllegalArgumentException("Game not found in database: " + info.getId());
        }

        // Set deleted flag in record
        target.setDeleted(true);

        // Update record on disk in .si5
        Scid5Index.updateEntry(si5Path, target.getGameNumber(), target);

        // Remove from active entries if not including deleted
        if (!includeDeleted) {
            entries.remove(target);
            refreshSnapshot();
        }
        searchResults.remove(target);

        revision++;
        if (listener != null) {
            listener.onProgress(100);
        }
        publish(new ChessDatabaseEvent(ChessDatabaseEvent.Type.GAME_DELETED, this, revision, List.of(target)));
    }

    @Override
    public void deleteGames(List<GameInfo> infos, ProgressListener listener) throws IOException {
        Objects.requireNonNull(infos, "infos");
        if (!open) {
            throw new IOException("SCID5 database is not open");
        }
        if (infos.isEmpty()) {
            if (listener != null) {
                listener.onProgress(100);
            }
            return;
        }

        List<GameInfo> deleted = new ArrayList<>(infos.size());
        Set<UUID> seen = new HashSet<>();
        int total = infos.size();

        try {
            for (int i = 0; i < total; i++) {
                GameInfo info = infos.get(i);
                if (info == null) {
                    continue;
                }
                Scid5GameInfo target = findEntryById(info.getId());
                if (target == null) {
                    throw new IllegalArgumentException("Game not found in database: " + info.getId());
                }
                if (!seen.add(target.getId())) {
                    continue;
                }
                boolean wasDeleted = target.isDeleted();
                target.setDeleted(true);
                try {
                    Scid5Index.updateEntry(si5Path, target.getGameNumber(), target);
                } catch (IOException | RuntimeException e) {
                    target.setDeleted(wasDeleted);
                    throw e;
                }
                if (!includeDeleted) {
                    entries.remove(target);
                }
                searchResults.remove(target);
                deleted.add(target);
                if (listener != null) {
                    listener.onProgress((int) (((long) (i + 1) * 100) / total));
                }
            }
        } finally {
            // Publish partial batch state whenever at least one deletion hit disk.
            if (!deleted.isEmpty()) {
                refreshSnapshot();
                revision++;
                publish(new ChessDatabaseEvent(ChessDatabaseEvent.Type.GAME_DELETED, this, revision, deleted));
            }
        }
    }

    private static int parseElo(String elo) {
        if (elo == null || elo.isBlank()) return 0;
        try {
            int val = Integer.parseInt(elo.trim());
            return Math.max(0, Math.min(4000, val));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    @Override
    public boolean supportsLiveView() {
        return true;
    }

    @Override
    public void search(SearchPattern pattern) {
        search(pattern, null);
    }

    @Override
    public void search(SearchPattern pattern, ProgressListener listener) {
        Objects.requireNonNull(pattern, "pattern");
        if (isCancelled(listener)) {
            return;
        }
        List<GameInfo> hits = searchSnapshot(pattern, listener);
        if (isCancelled(listener)) {
            return;
        }
        searchResults.clear();
        searchResults.addAll(hits);
        searchActive = true;
    }

    // Thread-safe two-phase search over an immutable index snapshot; never mutates searchResults.
    @Override
    public List<GameInfo> searchSnapshot(SearchPattern pattern, ProgressListener listener) {
        Objects.requireNonNull(pattern, "pattern");

        if (!pattern.isSearchGameData() && !pattern.isSearchPosition()) {
            return new ArrayList<>();
        }

        final Scid5GameInfo[] snapshot = this.entriesSnapshot;
        final int total = snapshot.length;
        if (total == 0) {
            if (listener != null && !listener.isCancelled()) {
                listener.onProgress(100);
            }
            return new ArrayList<>();
        }

        if (!pattern.isSearchPosition()) {
            return searchHeaders(snapshot, pattern, listener);
        }

        return searchPositionTwoPhase(snapshot, pattern, listener);
    }

    private void refreshSnapshot() {
        this.entriesSnapshot = entries.toArray(new Scid5GameInfo[0]);
    }

    private static ExecutorService getSearchPool() {
        ExecutorService pool = sharedSearchPool;
        if (pool != null) {
            return pool;
        }
        synchronized (Scid5ChessDatabase.class) {
            if (sharedSearchPool == null) {
                int threads = Math.max(1, Runtime.getRuntime().availableProcessors());
                ThreadFactory factory = r -> {
                    Thread t = new Thread(r, "scid5-search-worker-" + WORKER_SEQ.getAndIncrement());
                    t.setDaemon(true);
                    return t;
                };
                sharedSearchPool = Executors.newFixedThreadPool(threads, factory);
            }
            return sharedSearchPool;
        }
    }

    private ArrayList<GameInfo> searchHeaders(Scid5GameInfo[] snapshot,
                                              SearchPattern pattern,
                                              ProgressListener listener) {
        final int total = snapshot.length;
        int maxThreads = Math.max(1, Runtime.getRuntime().availableProcessors());
        int numThreads = Math.min(maxThreads, Math.max(1, total / HEADER_MIN_CHUNK));
        ArrayList<GameInfo> hits = new ArrayList<>();

        if (numThreads <= 1) {
            for (int i = 0; i < total; i++) {
                if (listener != null && (i % PHASE1_CANCEL_STRIDE == 0)) {
                    if (listener.isCancelled()) {
                        break;
                    }
                    listener.onProgress((int) ((long) i * 100L / total));
                }
                Scid5GameInfo entry = snapshot[i];
                if (pattern.matchesHeader(entry)) {
                    hits.add(entry);
                }
            }
        } else {
            int chunkSize = (total + numThreads - 1) / numThreads;
            List<Callable<List<GameInfo>>> tasks = new ArrayList<>(numThreads);
            AtomicInteger processed = new AtomicInteger(0);

            for (int t = 0; t < numThreads; t++) {
                final int start = t * chunkSize;
                final int end = Math.min(start + chunkSize, total);
                if (start >= end) {
                    break;
                }

                tasks.add(() -> {
                    List<GameInfo> localHits = new ArrayList<>();
                    int localCount = 0;
                    for (int i = start; i < end; i++) {
                        if (listener != null && (localCount % PHASE1_CANCEL_STRIDE == 0) && listener.isCancelled()) {
                            break;
                        }
                        Scid5GameInfo entry = snapshot[i];
                        if (pattern.matchesHeader(entry)) {
                            localHits.add(entry);
                        }
                        localCount++;
                        if (localCount >= PHASE1_CANCEL_STRIDE) {
                            if (listener != null) {
                                int curr = processed.addAndGet(localCount);
                                listener.onProgress((int) ((long) curr * 100L / total));
                            }
                            localCount = 0;
                        }
                    }
                    if (localCount > 0 && listener != null) {
                        int curr = processed.addAndGet(localCount);
                        listener.onProgress((int) ((long) curr * 100L / total));
                    }
                    return localHits;
                });
            }

            try {
                List<Future<List<GameInfo>>> futures = getSearchPool().invokeAll(tasks);
                for (Future<List<GameInfo>> f : futures) {
                    hits.addAll(f.get());
                }
            } catch (Exception ignored) {
            }
        }

        if (listener != null && !listener.isCancelled()) {
            listener.onProgress(100);
        }
        return hits;
    }

    private static final class Phase1Slice {
        final ArrayList<GameInfo> instantHits = new ArrayList<>();
        final ArrayList<Scid5GameInfo> candidates = new ArrayList<>();
    }

    private ArrayList<GameInfo> searchPositionTwoPhase(Scid5GameInfo[] snapshot,
                                                       SearchPattern pattern,
                                                       ProgressListener listener) {
        // Compute signatures once before worker threads read pattern concurrently.
        final Scid5StoredLine storedMatcher = pattern.getStoredLineMatcher();
        final boolean initialPosTarget = pattern.isInitialPosTarget();
        final boolean searchGameData = pattern.isSearchGameData();
        final Path targetSg5Path = this.sg5Path;
        final int total = snapshot.length;
        final int maxThreads = Math.max(1, Runtime.getRuntime().availableProcessors());

        // Phase 1: parallel in-RAM index pre-filter producing instant hits and .sg5 candidates.
        ArrayList<GameInfo> instantHits = new ArrayList<>();
        ArrayList<Scid5GameInfo> candidates = new ArrayList<>();
        runPhase1(snapshot, pattern, storedMatcher, initialPosTarget, searchGameData,
                maxThreads, listener, instantHits, candidates);

        if (isCancelled(listener) || candidates.isEmpty()) {
            if (listener != null && !listener.isCancelled()) {
                listener.onProgress(100);
            }
            return instantHits;
        }

        // Phase 2: evenly partition candidates and scan .sg5 with density-adaptive buffered I/O.
        long sg5Size = resolveFileSize(targetSg5Path);
        Scid5BlockReader.ReadMode readMode = Scid5BlockReader.chooseMode(sg5Size, candidates.size());
        ArrayList<GameInfo> phase2Hits = runPhase2(
                candidates, pattern, targetSg5Path, readMode, maxThreads, listener
        );

        if (listener != null && !listener.isCancelled()) {
            listener.onProgress(100);
        }

        return mergeByGameNumber(instantHits, phase2Hits);
    }

    private void runPhase1(Scid5GameInfo[] snapshot,
                           SearchPattern pattern,
                           Scid5StoredLine storedMatcher,
                           boolean initialPosTarget,
                           boolean searchGameData,
                           int maxThreads,
                           ProgressListener listener,
                           ArrayList<GameInfo> instantHits,
                           ArrayList<Scid5GameInfo> candidates) {
        final int total = snapshot.length;
        int numThreads = Math.min(maxThreads, Math.max(1, total / PHASE1_MIN_CHUNK));

        if (numThreads <= 1) {
            Phase1Slice slice = scanPhase1Range(
                    snapshot, 0, total, pattern, storedMatcher, initialPosTarget,
                    searchGameData, listener, null, total
            );
            instantHits.addAll(slice.instantHits);
            candidates.addAll(slice.candidates);
            return;
        }

        int chunkSize = (total + numThreads - 1) / numThreads;
        List<Callable<Phase1Slice>> tasks = new ArrayList<>(numThreads);
        AtomicInteger processed = new AtomicInteger(0);

        for (int t = 0; t < numThreads; t++) {
            final int start = t * chunkSize;
            final int end = Math.min(start + chunkSize, total);
            if (start >= end) {
                break;
            }
            tasks.add(() -> scanPhase1Range(
                    snapshot, start, end, pattern, storedMatcher, initialPosTarget,
                    searchGameData, listener, processed, total
            ));
        }

        try {
            List<Future<Phase1Slice>> futures = getSearchPool().invokeAll(tasks);
            for (Future<Phase1Slice> f : futures) {
                Phase1Slice slice = f.get();
                instantHits.addAll(slice.instantHits);
                candidates.addAll(slice.candidates);
            }
        } catch (Exception ignored) {
        }
    }

    private Phase1Slice scanPhase1Range(Scid5GameInfo[] snapshot,
                                        int start,
                                        int end,
                                        SearchPattern pattern,
                                        Scid5StoredLine storedMatcher,
                                        boolean initialPosTarget,
                                        boolean searchGameData,
                                        ProgressListener listener,
                                        AtomicInteger processed,
                                        int total) {
        Phase1Slice slice = new Phase1Slice();
        int localCount = 0;

        for (int i = start; i < end; i++) {
            if ((localCount % PHASE1_CANCEL_STRIDE == 0) && isCancelled(listener)) {
                break;
            }

            Scid5GameInfo entry = snapshot[i];
            localCount++;

            if (searchGameData && !pattern.matchesHeader(entry)) {
                localCount = flushPhase1Progress(localCount, processed, total, listener);
                continue;
            }

            if (entry.isModified() && entry.getModifiedGame() != null) {
                if (pattern.matchesPositionInGame(entry.getModifiedGame())) {
                    slice.instantHits.add(entry);
                }
                localCount = flushPhase1Progress(localCount, processed, total, listener);
                continue;
            }

            boolean stdStart = (entry.getFlags() & Scid5GameInfo.FLAG_CUSTOM_START) == 0;
            if (stdStart && initialPosTarget) {
                slice.instantHits.add(entry);
                localCount = flushPhase1Progress(localCount, processed, total, listener);
                continue;
            }

            if (stdStart && storedMatcher != null) {
                int sm = storedMatcher.match(entry.getStoredLineCode());
                if (sm >= 0) {
                    slice.instantHits.add(entry);
                    localCount = flushPhase1Progress(localCount, processed, total, listener);
                    continue;
                }
                // Only prune on mainline storedLineCode when game has no variations.
                if (sm == STORED_LINE_NO_MATCH && entry.getVariationRating() == 0) {
                    localCount = flushPhase1Progress(localCount, processed, total, listener);
                    continue;
                }
            }

            if (pattern.matchesScidPreFilter(entry)) {
                slice.candidates.add(entry);
            }

            localCount = flushPhase1Progress(localCount, processed, total, listener);
        }

        if (localCount > 0 && listener != null && processed != null) {
            int curr = processed.addAndGet(localCount);
            listener.onProgress((int) ((long) curr * PHASE1_PROGRESS_PCT / total));
        }

        return slice;
    }

    private static int flushPhase1Progress(int localCount,
                                           AtomicInteger processed,
                                           int total,
                                           ProgressListener listener) {
        if (localCount < PHASE1_CANCEL_STRIDE) {
            return localCount;
        }
        if (listener != null) {
            int curr = (processed != null) ? processed.addAndGet(localCount) : localCount;
            if (processed != null) {
                listener.onProgress((int) ((long) curr * PHASE1_PROGRESS_PCT / total));
            }
        }
        return 0;
    }

    private ArrayList<GameInfo> runPhase2(ArrayList<Scid5GameInfo> candidates,
                                          SearchPattern pattern,
                                          Path targetSg5Path,
                                          Scid5BlockReader.ReadMode readMode,
                                          int maxThreads,
                                          ProgressListener listener) {
        final int candCount = candidates.size();
        int numThreads = Math.min(maxThreads, Math.max(1, candCount / PHASE2_MIN_CHUNK));

        if (numThreads <= 1) {
            return scanPhase2Range(
                    candidates, 0, candCount, pattern, targetSg5Path, readMode, listener, null, candCount
            );
        }

        int chunkSize = (candCount + numThreads - 1) / numThreads;
        List<Callable<ArrayList<GameInfo>>> tasks = new ArrayList<>(numThreads);
        AtomicInteger processed = new AtomicInteger(0);

        for (int t = 0; t < numThreads; t++) {
            final int start = t * chunkSize;
            final int end = Math.min(start + chunkSize, candCount);
            if (start >= end) {
                break;
            }
            tasks.add(() -> scanPhase2Range(
                    candidates, start, end, pattern, targetSg5Path, readMode, listener, processed, candCount
            ));
        }

        ArrayList<GameInfo> hits = new ArrayList<>();
        List<Future<ArrayList<GameInfo>>> futures;
        try {
            futures = getSearchPool().invokeAll(tasks);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return hits;
        }

        // Isolate worker chunk errors so one failed Future never drops later chunks.
        for (Future<ArrayList<GameInfo>> f : futures) {
            try {
                hits.addAll(f.get());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception ignored) {
            }
        }
        return hits;
    }

    private ArrayList<GameInfo> scanPhase2Range(ArrayList<Scid5GameInfo> candidates,
                                                int start,
                                                int end,
                                                SearchPattern pattern,
                                                Path targetSg5Path,
                                                Scid5BlockReader.ReadMode readMode,
                                                ProgressListener listener,
                                                AtomicInteger processed,
                                                int totalCandidates) {
        ArrayList<GameInfo> localHits = new ArrayList<>();
        Scid5FastSearchScanner fastScanner = new Scid5FastSearchScanner(pattern);
        FileChannel myChannel = openReadChannel(targetSg5Path);
        Scid5BlockReader reader = (myChannel != null) ? new Scid5BlockReader(myChannel, readMode) : null;
        int localCount = 0;

        try {
            for (int i = start; i < end; i++) {
                if ((localCount % PHASE2_CANCEL_STRIDE == 0) && isCancelled(listener)) {
                    break;
                }

                Scid5GameInfo entry = candidates.get(i);
                if (reader != null) {
                    if (fastScanner.scanGame(reader, entry)) {
                        localHits.add(entry);
                    }
                } else {
                    try {
                        Game g = loadGame(entry);
                        if (g != null && pattern.matchesPositionInGame(g)) {
                            localHits.add(entry);
                        }
                    } catch (Exception ignored) {
                    }
                }

                localCount++;
                if (localCount >= PHASE2_CANCEL_STRIDE) {
                    if (listener != null) {
                        int curr = (processed != null) ? processed.addAndGet(localCount) : (i - start + 1);
                        int pct = PHASE1_PROGRESS_PCT
                                + (int) ((long) curr * (100 - PHASE1_PROGRESS_PCT) / totalCandidates);
                        listener.onProgress(Math.min(99, pct));
                    }
                    localCount = 0;
                }
            }
            if (localCount > 0 && listener != null && processed != null) {
                int curr = processed.addAndGet(localCount);
                int pct = PHASE1_PROGRESS_PCT
                        + (int) ((long) curr * (100 - PHASE1_PROGRESS_PCT) / totalCandidates);
                listener.onProgress(Math.min(99, pct));
            }
        } finally {
            if (myChannel != null) {
                try {
                    myChannel.close();
                } catch (IOException ignored) {
                }
            }
        }

        return localHits;
    }

    // Merge two ascending-order game lists in O(N + M) without re-sorting.
    private static ArrayList<GameInfo> mergeByGameNumber(ArrayList<GameInfo> first,
                                                         ArrayList<GameInfo> second) {
        if (first.isEmpty()) {
            return second;
        }
        if (second.isEmpty()) {
            return first;
        }

        ArrayList<GameInfo> merged = new ArrayList<>(first.size() + second.size());
        int i = 0;
        int j = 0;
        while (i < first.size() && j < second.size()) {
            Scid5GameInfo a = (Scid5GameInfo) first.get(i);
            Scid5GameInfo b = (Scid5GameInfo) second.get(j);
            if (a.getGameNumber() <= b.getGameNumber()) {
                merged.add(a);
                i++;
            } else {
                merged.add(b);
                j++;
            }
        }
        while (i < first.size()) {
            merged.add(first.get(i++));
        }
        while (j < second.size()) {
            merged.add(second.get(j++));
        }
        return merged;
    }

    private static boolean isCancelled(ProgressListener listener) {
        return listener != null && listener.isCancelled();
    }

    private static long resolveFileSize(Path path) {
        if (path == null || !Files.exists(path)) {
            return 0L;
        }
        try {
            return Files.size(path);
        } catch (IOException e) {
            return 0L;
        }
    }

    private static FileChannel openReadChannel(Path path) {
        if (path == null || !Files.exists(path)) {
            return null;
        }
        try {
            return FileChannel.open(path, StandardOpenOption.READ);
        } catch (IOException e) {
            return null;
        }
    }

    @Override
    public void addListener(ChessDatabaseListener listener) {
        listeners.add(Objects.requireNonNull(listener, "listener"));
    }

    @Override
    public void removeListener(ChessDatabaseListener listener) {
        listeners.remove(listener);
    }

    public long getRevision() {
        return revision;
    }

    @Override
    public PlayerSummary playerFromGame(GameInfo info, PlayerSide side) {
        if (info == null || side == null) {
            return null;
        }
        if (info instanceof Scid5GameInfo sgi) {
            int id = (side == PlayerSide.WHITE) ? sgi.getWhiteId() : sgi.getBlackId();
            String name = (side == PlayerSide.WHITE) ? sgi.getWhite() : sgi.getBlack();
            if (PlayerDirectoryScanner.isBlankPlayer(name)) {
                return null;
            }
            return PlayerSummary.forTarget(id, name.trim());
        }
        return ChessDatabase.super.playerFromGame(info, side);
    }

    @Override
    public PlayerDirectory scanPlayers(ProgressListener listener) {
        int playerCount = namebase.getPlayerCount();
        Scid5GameInfo[] snapshot = entriesSnapshot;
        if (playerCount <= 0 || snapshot.length == 0) {
            if (listener != null) {
                listener.onProgress(100);
            }
            return new PlayerDirectory(revision, List.of());
        }

        int[] counts = new int[playerCount];
        int[] peakElos = new int[playerCount];
        int[] latestElos = new int[playerCount];
        int[] latestEloDates = new int[playerCount];
        int[] lastDates = new int[playerCount];

        int total = snapshot.length;
        for (int i = 0; i < total; i++) {
            if ((i % PHASE1_CANCEL_STRIDE) == 0) {
                if (isCancelled(listener)) {
                    return new PlayerDirectory(revision, List.of());
                }
                if (listener != null) {
                    listener.onProgress((int) (((long) i * 85L) / total));
                }
            }
            Scid5GameInfo g = snapshot[i];
            int date = g.getGameDatePacked();
            PlayerDirectoryScanner.updateIndexedStats(
                    g.getWhiteId(), g.getWhiteEloVal(), date,
                    counts, peakElos, latestElos, latestEloDates, lastDates
            );
            PlayerDirectoryScanner.updateIndexedStats(
                    g.getBlackId(), g.getBlackEloVal(), date,
                    counts, peakElos, latestElos, latestEloDates, lastDates
            );
        }

        ArrayList<PlayerSummary> rows = new ArrayList<>();
        for (int id = 0; id < playerCount; id++) {
            if ((id % PHASE1_CANCEL_STRIDE) == 0 && isCancelled(listener)) {
                return new PlayerDirectory(revision, List.of());
            }
            if (counts[id] <= 0) {
                continue;
            }
            String name = namebase.getPlayer(id);
            if (PlayerDirectoryScanner.isBlankPlayer(name)) {
                continue;
            }
            rows.add(new PlayerSummary(
                    id,
                    name.trim(),
                    counts[id],
                    peakElos[id],
                    latestElos[id],
                    PlayerDirectoryScanner.extractYear(lastDates[id])
            ));
        }

        if (listener != null && !listener.isCancelled()) {
            listener.onProgress(100);
        }
        return new PlayerDirectory(revision, rows);
    }

    @Override
    public List<GameInfo> findPlayerGames(List<PlayerSummary> targets) {
        if (targets == null || targets.isEmpty()) {
            return new ArrayList<>();
        }
        int playerCount = namebase.getPlayerCount();
        boolean[] idMask = PlayerDirectoryScanner.buildIdMask(targets, playerCount);
        Set<String> fallbackNames = new HashSet<>();
        for (PlayerSummary target : targets) {
            if (target != null && target.getPlayerId() < 0 && !target.getName().isBlank()) {
                fallbackNames.add(target.getName().trim());
            }
        }

        Scid5GameInfo[] snapshot = entriesSnapshot;
        ArrayList<GameInfo> hits = new ArrayList<>();
        for (int i = 0; i < snapshot.length; i++) {
            Scid5GameInfo g = snapshot[i];
            int wid = g.getWhiteId();
            int bid = g.getBlackId();
            boolean hitById = idMask != null
                    && ((wid >= 0 && wid < idMask.length && idMask[wid])
                    || (bid >= 0 && bid < idMask.length && idMask[bid]));
            if (hitById) {
                hits.add(g);
                continue;
            }
            if (!fallbackNames.isEmpty()
                    && (fallbackNames.contains(g.getWhite().trim())
                    || fallbackNames.contains(g.getBlack().trim()))) {
                hits.add(g);
            }
        }
        return hits;
    }

    private void publish(ChessDatabaseEvent event) {
        for (ChessDatabaseListener listener : List.copyOf(listeners)) {
            listener.onDatabaseChanged(event);
        }
    }
}
