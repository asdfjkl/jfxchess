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

    private static final int[] EMPTY_INTS = new int[0];
    private static final int PHASE1_MIN_CHUNK = 2048;
    private static final int PHASE2_MIN_CHUNK = 64;
    private static final int PHASE1_CANCEL_STRIDE = 256;
    private static final int PHASE2_CANCEL_STRIDE = 64;
    private static final int PHASE1_PROGRESS_PCT = 30;
    private static final int HEADER_MIN_CHUNK = 5000;
    private static final int STORED_LINE_NONE = 0;
    private static final int STORED_LINE_NO_MATCH = -2;
    private static final long SG5_BLOCK_BYTES = 131072L;
    private static final int IO_BUFFER_BYTES = 65536;
    private static final int SCRATCH_INIT_BYTES = 4096;
    private static final int MAX_ELO_VALUE = 4000;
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

    private final Scid5PackedIndex packedIndex = new Scid5PackedIndex();
    private int[] searchResultNums = EMPTY_INTS;
    private boolean searchMatchedAllActive = false;
    private boolean searchActive;
    private boolean includeDeleted = false;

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

        this.packedIndex.clear();
        this.packedIndex.setDeletedMode(currentDeletedMode());
        this.searchResultNums = EMPTY_INTS;
        this.searchMatchedAllActive = false;
        this.searchActive = false;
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

        this.packedIndex.clear();
        this.packedIndex.setDeletedMode(currentDeletedMode());
        this.searchResultNums = EMPTY_INTS;
        this.searchMatchedAllActive = false;
        this.searchActive = false;
        this.revision = 0;

        publish(new ChessDatabaseEvent(ChessDatabaseEvent.Type.DATABASE_OPENED, this, revision, null));
    }

    @Override
    public void close() throws IOException {
        this.open = false;
        this.packedIndex.clear();
        this.searchResultNums = EMPTY_INTS;
        this.searchMatchedAllActive = false;
        this.searchActive = false;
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
        return packedIndex.getNamebase();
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
            // Stage namebase and packed chunks locally so cancelled scans leave live state intact.
            Scid5Namebase scannedNamebase = new Scid5Namebase();
            if (sn5Path != null && Files.exists(sn5Path)) {
                scannedNamebase.read(sn5Path);
            }
            if (isCancelled(listener)) {
                return;
            }
            Scid5PackedIndex scanned = Scid5PackedIndex.readFile(
                    si5Path, scannedNamebase, currentDeletedMode(), listener);
            if (scanned == null || isCancelled(listener)) {
                return;
            }
            packedIndex.adoptFrom(scanned);
            revision++;
            publish(new ChessDatabaseEvent(ChessDatabaseEvent.Type.INDEX_REBUILT, this, revision, null));
        } catch (IOException e) {
            throw new RuntimeException("Failed to scan SCID5 games: " + e.getMessage(), e);
        }
    }

    private Scid5PackedIndex.DeletedMode currentDeletedMode() {
        return includeDeleted
                ? Scid5PackedIndex.DeletedMode.INCLUDE_DELETED
                : Scid5PackedIndex.DeletedMode.EXCLUDE_DELETED;
    }

    public void setIncludeDeleted(boolean include) {
        if (this.includeDeleted != include) {
            this.includeDeleted = include;
            packedIndex.setDeletedMode(currentDeletedMode());
        }
    }

    public boolean isIncludeDeleted() {
        return includeDeleted;
    }

    public ArrayList<GameInfo> getAllEntries() {
        return new ArrayList<>(packedIndex.allView());
    }

    @Override
    public ArrayList<GameInfo> getIndex() {
        return new ArrayList<>(packedIndex.activeView());
    }

    @Override
    public List<GameInfo> getIndexView() {
        return packedIndex.activeView();
    }

    @Override
    public int getGameCount() {
        return packedIndex.getActiveCount();
    }

    @Override
    public GameInfo getGameAt(int index) {
        return packedIndex.activeView().get(index);
    }

    @Override
    public GameInfo findGameById(UUID id) {
        int gameNum = packedIndex.resolveGameNumber(id);
        if (gameNum < 0) {
            return null;
        }
        Scid5PackedIndex.Snapshot snap = packedIndex.getSnapshot();
        if (!includeDeleted && (snap.flags(gameNum) & Scid5GameInfo.FLAG_DELETE) != 0) {
            return null;
        }
        return snap.materialize(gameNum);
    }

    @Override
    public int indexOfGameId(UUID id) {
        Scid5PackedIndex.IndexView view = (Scid5PackedIndex.IndexView) packedIndex.activeView();
        return view.indexOfId(id);
    }

    @Override
    public int indexOf(GameInfo info) {
        if (info == null) {
            return -1;
        }
        return indexOfGameId(info.getId());
    }

    @Override
    public ArrayList<GameInfo> getSearchResults() {
        return new ArrayList<>(getSearchResultsView());
    }

    @Override
    public List<GameInfo> getSearchResultsView() {
        Scid5PackedIndex.Snapshot snap = packedIndex.getSnapshot();
        if (searchMatchedAllActive) {
            return snap.activeView();
        }
        return snap.viewForRows(searchResultNums);
    }

    @Override
    public boolean isSearchActive() {
        return searchActive;
    }

    @Override
    public void resetSearch() {
        searchResultNums = EMPTY_INTS;
        searchMatchedAllActive = false;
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
        int gameNum = packedIndex.resolveGameNumber(info.getId());
        if (gameNum < 0) {
            throw new IOException("Game not found in database: " + info.getId());
        }

        Scid5PackedIndex.Snapshot snap = packedIndex.getSnapshot();
        Game modGame = snap.getModifiedGame(gameNum);
        if (modGame != null) {
            return modGame;
        }

        if (sg5Path == null || !Files.exists(sg5Path)) {
            throw new IOException("SCID5 game data file (.sg5) not found: " + sg5Path);
        }

        long offset = snap.sg5Offset(gameNum);
        int length = snap.sg5Length(gameNum);
        byte[] blob = new byte[length];

        try (RandomAccessFile raf = new RandomAccessFile(sg5Path.toFile(), "r")) {
            raf.seek(offset);
            raf.readFully(blob);
        }

        return Scid5MoveDecoder.decode(blob, 0, length, snap.materialize(gameNum));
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

        Scid5PackedIndex.Snapshot snap = packedIndex.getSnapshot();
        Scid5PackedIndex.IndexView directView = (games instanceof Scid5PackedIndex.IndexView v
                && v.belongsTo(packedIndex)) ? v : null;

        byte[] scratch = new byte[SCRATCH_INIT_BYTES];
        int lastPct = -1;
        try (RandomAccessFile raf = new RandomAccessFile(sg5Path.toFile(), "r")) {
            for (int i = 0; i < total; i++) {
                if (listener != null && listener.isCancelled()) {
                    return;
                }
                int gameNum = resolveBatchGameNum(directView, games, i);
                if (gameNum < 0) {
                    GameInfo raw = games.get(i);
                    throw new IOException("Game not found in database: "
                            + (raw != null ? raw.getId() : null));
                }

                Scid5GameInfo scidInfo = snap.materialize(gameNum);
                Game game;
                Game modGame = snap.getModifiedGame(gameNum);
                if (modGame != null) {
                    game = modGame;
                } else {
                    int length = snap.sg5Length(gameNum);
                    if (length > scratch.length) {
                        scratch = new byte[length];
                    }
                    raf.seek(snap.sg5Offset(gameNum));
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

        Scid5PackedIndex.Snapshot snap = packedIndex.getSnapshot();
        Scid5PackedIndex.IndexView directView = (games instanceof Scid5PackedIndex.IndexView v
                && v.belongsTo(packedIndex)) ? v : null;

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

                int gameNum = resolveBatchGameNum(directView, games, i);
                if (gameNum < 0) {
                    GameInfo raw = games.get(i);
                    throw new IOException("Game not found in database: "
                            + (raw != null ? raw.getId() : null));
                }

                scanner.scanPacked(reader, snap, gameNum, maxPlies, visitor);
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

    private int resolveBatchGameNum(Scid5PackedIndex.IndexView directView,
                                    List<GameInfo> games,
                                    int index) {
        if (directView != null) {
            return directView.gameNumberAt(index);
        }
        GameInfo info = games.get(index);
        if (info == null) {
            return -1;
        }
        return packedIndex.resolveGameNumber(info.getId());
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

        Scid5Namebase namebase = packedIndex.getNamebase();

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
        long currentBlock = currentOffset / SG5_BLOCK_BYTES;
        long endBlock = (currentOffset + dataSize - 1) / SG5_BLOCK_BYTES;
        long actualOffset = currentOffset;

        if (endBlock != currentBlock) {
            long nextBlockOffset = (currentBlock + 1) * SG5_BLOCK_BYTES;
            int pad = (int) (nextBlockOffset - currentOffset);
            byte[] padBytes = new byte[pad];
            Files.write(sg5Path, padBytes, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            actualOffset = nextBlockOffset;
        }

        Files.write(sg5Path, Arrays.copyOf(blob, dataSize), StandardOpenOption.CREATE, StandardOpenOption.APPEND);

        // 4. Construct Scid5GameInfo record and encode 56-byte .si5 payload
        int newGameNumber = packedIndex.getTotalGames();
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

        info.setResult(result != null ? result : DEFAULT_RESULT);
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

        // 5. Append 56-byte record to .si5 and packed in-memory store
        byte[] recordBytes = Scid5Index.encodeEntryToBytes(info);
        Files.write(si5Path, recordBytes, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        packedIndex.appendRecord(recordBytes);
        revision++;

        Scid5GameInfo liveInfo = packedIndex.materialize(newGameNumber);
        publish(new ChessDatabaseEvent(ChessDatabaseEvent.Type.GAME_APPENDED, this, revision, List.of(liveInfo)));
        return liveInfo;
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
        Scid5PackedIndex.IntList importedNums = new Scid5PackedIndex.IntList();
        long currentSg5Offset = Files.exists(sg5Path) ? Files.size(sg5Path) : 0L;
        Scid5Namebase namebase = packedIndex.getNamebase();

        try (OutputStream sn5FileOut = Files.newOutputStream(sn5Path, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
             BufferedOutputStream sn5Out = new BufferedOutputStream(sn5FileOut, IO_BUFFER_BYTES);
             OutputStream sg5FileOut = Files.newOutputStream(sg5Path, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
             BufferedOutputStream sg5Out = new BufferedOutputStream(sg5FileOut, IO_BUFFER_BYTES);
             OutputStream si5FileOut = Files.newOutputStream(si5Path, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
             BufferedOutputStream si5Out = new BufferedOutputStream(si5FileOut, IO_BUFFER_BYTES)) {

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
                                        importedNums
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
                                        importedNums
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
                Scid5PackedIndex.Snapshot srcSnap = scidSource.packedIndex.getSnapshot();
                Scid5PackedIndex.IndexView srcDirect = (gamesToImport instanceof Scid5PackedIndex.IndexView v
                        && v.belongsTo(scidSource.packedIndex)) ? v : null;

                try (RandomAccessFile srcRaf = new RandomAccessFile(srcSg5.toFile(), "r")) {
                    for (int i = 0; i < total; i++) {
                        if (listener != null && listener.isCancelled()) {
                            break;
                        }
                        int srcGameNum = scidSource.resolveBatchGameNum(srcDirect, gamesToImport, i);
                        if (srcGameNum >= 0 && srcSnap.getModifiedGame(srcGameNum) == null) {
                            Scid5GameInfo srcInfo = srcSnap.materialize(srcGameNum);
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

                            long currentBlock = currentSg5Offset / SG5_BLOCK_BYTES;
                            long endBlock = (currentSg5Offset + dataSize - 1) / SG5_BLOCK_BYTES;
                            long actualOffset = currentSg5Offset;
                            if (endBlock != currentBlock) {
                                long nextBlockOffset = (currentBlock + 1) * SG5_BLOCK_BYTES;
                                int pad = (int) (nextBlockOffset - currentSg5Offset);
                                byte[] padBytes = new byte[pad];
                                sg5Out.write(padBytes);
                                actualOffset = nextBlockOffset;
                            }
                            sg5Out.write(blob, 0, dataSize);
                            currentSg5Offset = actualOffset + dataSize;

                            int newGameNumber = packedIndex.getTotalGames();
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

                            packedIndex.appendBatch(indexBytes);
                            importedNums.add(newGameNumber);
                        } else {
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
                                        importedNums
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
                                importedNums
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
            if (!importedNums.isEmpty()) {
                packedIndex.finishBatch();
                revision++;
                List<GameInfo> importedView = packedIndex.getSnapshot().viewForRows(importedNums.toArray());
                publish(new ChessDatabaseEvent(ChessDatabaseEvent.Type.GAME_APPENDED, this, revision, importedView));
            }
        }
    }

    private long appendEncodedToStreams(Map<String, String> headers,
                                        Scid5EncodeResult enc,
                                        long currentSg5Offset,
                                        OutputStream sn5Out,
                                        OutputStream sg5Out,
                                        OutputStream si5Out,
                                        Scid5PackedIndex.IntList importedNums) throws IOException {
        Objects.requireNonNull(enc, "enc");
        validateSg5Size(enc.dataSize);

        Scid5Namebase namebase = packedIndex.getNamebase();
        Map<String, String> safeHeaders = (headers != null) ? headers : Collections.emptyMap();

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

        long currentBlock = currentSg5Offset / SG5_BLOCK_BYTES;
        long endBlock = (currentSg5Offset + dataSize - 1) / SG5_BLOCK_BYTES;
        long actualOffset = currentSg5Offset;

        if (endBlock != currentBlock) {
            long nextBlockOffset = (currentBlock + 1) * SG5_BLOCK_BYTES;
            int pad = (int) (nextBlockOffset - currentSg5Offset);
            byte[] padBytes = new byte[pad];
            sg5Out.write(padBytes);
            actualOffset = nextBlockOffset;
        }

        sg5Out.write(blob, 0, dataSize);

        int newGameNumber = packedIndex.getTotalGames();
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
        info.setResult(result != null ? result : DEFAULT_RESULT);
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

        packedIndex.appendBatch(indexBytes);
        importedNums.add(newGameNumber);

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
        int gameNum = packedIndex.resolveGameNumber(currentGameInfo.getId());
        if (gameNum < 0) {
            throw new IllegalArgumentException("Game not found in database: " + currentGameInfo.getId());
        }
        Scid5GameInfo target = packedIndex.materialize(gameNum);

        // 1. Encode new game and enforce 17-bit .sg5 size limit before touching files
        Scid5EncodeResult enc = Scid5MoveEncoder.encode(newGame);
        byte[] blob = enc.data;
        int dataSize = enc.dataSize;
        validateSg5Size(dataSize);

        Scid5Namebase namebase = packedIndex.getNamebase();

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
            long currentBlock = currentOffset / SG5_BLOCK_BYTES;
            long endBlock = (currentOffset + dataSize - 1) / SG5_BLOCK_BYTES;
            actualOffset = currentOffset;

            if (endBlock != currentBlock) {
                long nextBlockOffset = (currentBlock + 1) * SG5_BLOCK_BYTES;
                int pad = (int) (nextBlockOffset - currentOffset);
                byte[] padBytes = new byte[pad];
                Files.write(sg5Path, padBytes, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                actualOffset = nextBlockOffset;
            }

            Files.write(sg5Path, Arrays.copyOf(blob, dataSize), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }

        // 4. Build updated record and encode 56-byte .si5 payload
        int mergedFlags = (target.getFlags() & ~COMPUTED_FLAGS_MASK)
                | (enc.flags & COMPUTED_FLAGS_MASK);
        Scid5GameInfo updated = new Scid5GameInfo(target.getId());
        updated.setGameNumber(gameNum);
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

        // 5. Update .si5 on disk before copy-on-write swapping the live packed chunk
        byte[] recordBytes = Scid5Index.encodeEntryToBytes(updated);
        long indexOffset = (long) gameNum * Scid5Index.INDEX_ENTRY_SIZE;
        try (RandomAccessFile raf = new RandomAccessFile(si5Path.toFile(), "rw")) {
            raf.seek(indexOffset);
            raf.write(recordBytes);
        }
        packedIndex.replaceRecord(gameNum, recordBytes);

        // 6. Notify
        revision++;
        if (listener != null) {
            listener.onProgress(100);
        }
        Scid5GameInfo liveUpdated = packedIndex.materialize(gameNum);
        publish(new ChessDatabaseEvent(ChessDatabaseEvent.Type.GAME_REPLACED, this, revision, List.of(liveUpdated)));
    }

    private static String normalizeResult(String result) {
        if (result == null || result.isBlank()) {
            return DEFAULT_RESULT;
        }
        return result.trim();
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

        int gameNum = packedIndex.resolveGameNumber(info.getId());
        if (gameNum < 0) {
            throw new IllegalArgumentException("Game not found in database: " + info.getId());
        }

        Scid5GameInfo detached = copyWithDeletedFlag(packedIndex.materialize(gameNum));
        Scid5Index.updateEntry(si5Path, gameNum, detached);

        packedIndex.markDeleted(gameNum, Scid5PackedIndex.PublishMode.IMMEDIATE);
        removeFromSearchResults(gameNum);

        revision++;
        if (listener != null) {
            listener.onProgress(100);
        }
        publish(new ChessDatabaseEvent(ChessDatabaseEvent.Type.GAME_DELETED, this, revision, List.of(detached)));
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
        Set<Integer> seen = new HashSet<>();
        Set<Integer> deletedNums = new HashSet<>();
        int total = infos.size();

        try {
            for (int i = 0; i < total; i++) {
                GameInfo info = infos.get(i);
                if (info == null) {
                    continue;
                }
                int gameNum = packedIndex.resolveGameNumber(info.getId());
                if (gameNum < 0) {
                    throw new IllegalArgumentException("Game not found in database: " + info.getId());
                }
                if (!seen.add(gameNum)) {
                    continue;
                }
                Scid5GameInfo detached = copyWithDeletedFlag(packedIndex.materialize(gameNum));
                Scid5Index.updateEntry(si5Path, gameNum, detached);
                packedIndex.markDeleted(gameNum, Scid5PackedIndex.PublishMode.DEFER);
                deletedNums.add(gameNum);
                deleted.add(detached);
                if (listener != null) {
                    listener.onProgress((int) (((long) (i + 1) * 100) / total));
                }
            }
        } finally {
            // Publish partial batch state whenever at least one deletion hit disk.
            if (!deleted.isEmpty()) {
                packedIndex.publishSnapshot();
                if (!deletedNums.isEmpty()) {
                    removeBatchFromSearchResults(deletedNums);
                }
                revision++;
                publish(new ChessDatabaseEvent(ChessDatabaseEvent.Type.GAME_DELETED, this, revision, deleted));
            }
        }
    }

    // Build an unbound copy with FLAG_DELETE set so disk writes never mutate live chunks prematurely.
    private static Scid5GameInfo copyWithDeletedFlag(Scid5GameInfo source) {
        Scid5GameInfo copy = new Scid5GameInfo(source.getGameNumber());
        copy.setSg5Offset(source.getSg5Offset());
        copy.setSg5Length(source.getSg5Length());
        copy.setWhiteId(source.getWhiteId());
        copy.setBlackId(source.getBlackId());
        copy.setEventId(source.getEventId());
        copy.setSiteId(source.getSiteId());
        copy.setRoundId(source.getRoundId());
        copy.setVariant(source.getVariant());
        copy.setWhiteEloVal(source.getWhiteEloVal());
        copy.setBlackEloVal(source.getBlackEloVal());
        copy.setWhiteRatingType(source.getWhiteRatingType());
        copy.setBlackRatingType(source.getBlackRatingType());
        copy.setGameDatePacked(source.getGameDatePacked());
        copy.setEventDatePacked(source.getEventDatePacked());
        copy.setHalfMoves(source.getHalfMoves());
        copy.setFlags(source.getFlags() | Scid5GameInfo.FLAG_DELETE);
        copy.setStoredLineCode(source.getStoredLineCode());
        copy.setFinalMatSig(source.getFinalMatSig());
        copy.setHomePawnCount(source.getHomePawnCount());
        copy.setHomePawnDataPacked(source.getHomePawnDataPacked());
        copy.setEcoCode(source.getEcoCode());
        copy.setResult(source.getResult());
        copy.setCommentRating(source.getCommentRating());
        copy.setVariationRating(source.getVariationRating());
        copy.setNagRating(source.getNagRating());
        copy.markValid();
        return copy;
    }

    private void removeFromSearchResults(int gameNum) {
        if (!searchActive || searchMatchedAllActive || searchResultNums.length == 0) {
            return;
        }
        int idx = Arrays.binarySearch(searchResultNums, gameNum);
        if (idx < 0) {
            return;
        }
        int[] next = new int[searchResultNums.length - 1];
        if (idx > 0) {
            System.arraycopy(searchResultNums, 0, next, 0, idx);
        }
        int tail = searchResultNums.length - idx - 1;
        if (tail > 0) {
            System.arraycopy(searchResultNums, idx + 1, next, idx, tail);
        }
        searchResultNums = next;
    }

    private void removeBatchFromSearchResults(Set<Integer> removed) {
        if (!searchActive || searchMatchedAllActive || searchResultNums.length == 0) {
            return;
        }
        Scid5PackedIndex.IntList kept = new Scid5PackedIndex.IntList();
        for (int num : searchResultNums) {
            if (!removed.contains(num)) {
                kept.add(num);
            }
        }
        searchResultNums = kept.toArray();
    }

    private static int parseElo(String elo) {
        if (elo == null || elo.isBlank()) {
            return 0;
        }
        try {
            int val = Integer.parseInt(elo.trim());
            return Math.max(0, Math.min(MAX_ELO_VALUE, val));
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
        SearchOutcome outcome = runSearch(pattern, listener);
        if (isCancelled(listener)) {
            return;
        }
        searchMatchedAllActive = outcome.allActiveMatched;
        searchResultNums = outcome.allActiveMatched ? EMPTY_INTS : outcome.gameNums;
        searchActive = true;
    }

    // Thread-safe two-phase search over an immutable packed snapshot; never mutates searchResultNums.
    @Override
    public List<GameInfo> searchSnapshot(SearchPattern pattern, ProgressListener listener) {
        Objects.requireNonNull(pattern, "pattern");
        SearchOutcome outcome = runSearch(pattern, listener);
        if (outcome.allActiveMatched) {
            return outcome.snap.activeView();
        }
        return outcome.snap.viewForRows(outcome.gameNums);
    }

    private static final class SearchOutcome {
        final Scid5PackedIndex.Snapshot snap;
        final int[] gameNums;
        final boolean allActiveMatched;

        SearchOutcome(Scid5PackedIndex.Snapshot snap, int[] gameNums, boolean allActiveMatched) {
            this.snap = snap;
            this.gameNums = gameNums;
            this.allActiveMatched = allActiveMatched;
        }
    }

    private SearchOutcome runSearch(SearchPattern pattern, ProgressListener listener) {
        final Scid5PackedIndex.Snapshot snap = packedIndex.getSnapshot();
        if (!pattern.isSearchGameData() && !pattern.isSearchPosition()) {
            return new SearchOutcome(snap, EMPTY_INTS, false);
        }
        if (snap.activeCount == 0) {
            if (listener != null && !listener.isCancelled()) {
                listener.onProgress(100);
            }
            return new SearchOutcome(snap, EMPTY_INTS, false);
        }

        if (!pattern.isSearchPosition()) {
            int[] hits = searchHeaders(snap, pattern, listener);
            boolean allMatched = (!isCancelled(listener) && hits.length == snap.activeCount);
            return new SearchOutcome(snap, allMatched ? EMPTY_INTS : hits, allMatched);
        }

        return searchPositionTwoPhase(snap, pattern, listener);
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

    private int[] searchHeaders(Scid5PackedIndex.Snapshot snap,
                                SearchPattern pattern,
                                ProgressListener listener) {
        final int total = snap.activeCount;
        final SearchPattern.ScidHeaderFilter filter = pattern.compileScidFilter(snap.namebase);
        int maxThreads = Math.max(1, Runtime.getRuntime().availableProcessors());
        int numThreads = Math.min(maxThreads, Math.max(1, total / HEADER_MIN_CHUNK));
        Scid5PackedIndex.IntList hits = new Scid5PackedIndex.IntList();

        if (numThreads <= 1) {
            for (int i = 0; i < total; i++) {
                if (listener != null && (i % PHASE1_CANCEL_STRIDE == 0)) {
                    if (listener.isCancelled()) {
                        break;
                    }
                    listener.onProgress((int) ((long) i * 100L / total));
                }
                int gameNum = snap.activeGameAt(i);
                if (filter.matches(snap, gameNum)) {
                    hits.add(gameNum);
                }
            }
        } else {
            int chunkSize = (total + numThreads - 1) / numThreads;
            List<Callable<Scid5PackedIndex.IntList>> tasks = new ArrayList<>(numThreads);
            AtomicInteger processed = new AtomicInteger(0);

            for (int t = 0; t < numThreads; t++) {
                final int start = t * chunkSize;
                final int end = Math.min(start + chunkSize, total);
                if (start >= end) {
                    break;
                }

                tasks.add(() -> {
                    Scid5PackedIndex.IntList localHits = new Scid5PackedIndex.IntList();
                    int localCount = 0;
                    for (int i = start; i < end; i++) {
                        if (listener != null && (localCount % PHASE1_CANCEL_STRIDE == 0) && listener.isCancelled()) {
                            break;
                        }
                        int gameNum = snap.activeGameAt(i);
                        if (filter.matches(snap, gameNum)) {
                            localHits.add(gameNum);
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
                List<Future<Scid5PackedIndex.IntList>> futures = getSearchPool().invokeAll(tasks);
                for (Future<Scid5PackedIndex.IntList> f : futures) {
                    hits.addAll(f.get());
                }
            } catch (Exception ignored) {
            }
        }

        if (listener != null && !listener.isCancelled()) {
            listener.onProgress(100);
        }
        return hits.toArray();
    }

    private static final class Phase1Slice {
        final Scid5PackedIndex.IntList instantHits = new Scid5PackedIndex.IntList();
        final Scid5PackedIndex.IntList candidates = new Scid5PackedIndex.IntList();
    }

    private SearchOutcome searchPositionTwoPhase(Scid5PackedIndex.Snapshot snap,
                                                 SearchPattern pattern,
                                                 ProgressListener listener) {
        // Compute signatures and header masks once before worker threads read them concurrently.
        final Scid5StoredLine storedMatcher = pattern.getStoredLineMatcher();
        final boolean initialPosTarget = pattern.isInitialPosTarget();
        final boolean searchGameData = pattern.isSearchGameData();
        final SearchPattern.ScidHeaderFilter headerFilter = searchGameData
                ? pattern.compileScidFilter(snap.namebase)
                : null;
        final Path targetSg5Path = this.sg5Path;
        final int maxThreads = Math.max(1, Runtime.getRuntime().availableProcessors());

        // Phase 1: parallel in-RAM packed index pre-filter producing instant hits and .sg5 candidates.
        Scid5PackedIndex.IntList instantHits = new Scid5PackedIndex.IntList();
        Scid5PackedIndex.IntList candidates = new Scid5PackedIndex.IntList();
        runPhase1(snap, pattern, headerFilter, storedMatcher, initialPosTarget,
                maxThreads, listener, instantHits, candidates);

        if (isCancelled(listener) || candidates.isEmpty()) {
            if (listener != null && !listener.isCancelled()) {
                listener.onProgress(100);
            }
            boolean allMatched = (!isCancelled(listener) && instantHits.size() == snap.activeCount);
            return new SearchOutcome(snap, allMatched ? EMPTY_INTS : instantHits.toArray(), allMatched);
        }

        // Phase 2: evenly partition candidates and scan .sg5 with density-adaptive buffered I/O.
        long sg5Size = resolveFileSize(targetSg5Path);
        Scid5BlockReader.ReadMode readMode = Scid5BlockReader.chooseMode(sg5Size, candidates.size());
        int[] phase2Hits = runPhase2(
                snap, candidates, pattern, targetSg5Path, readMode, maxThreads, listener
        );

        if (listener != null && !listener.isCancelled()) {
            listener.onProgress(100);
        }

        int[] merged = mergeAscendingInts(instantHits.toArray(), phase2Hits);
        boolean allMatched = (!isCancelled(listener) && merged.length == snap.activeCount);
        return new SearchOutcome(snap, allMatched ? EMPTY_INTS : merged, allMatched);
    }

    private void runPhase1(Scid5PackedIndex.Snapshot snap,
                           SearchPattern pattern,
                           SearchPattern.ScidHeaderFilter headerFilter,
                           Scid5StoredLine storedMatcher,
                           boolean initialPosTarget,
                           int maxThreads,
                           ProgressListener listener,
                           Scid5PackedIndex.IntList instantHits,
                           Scid5PackedIndex.IntList candidates) {
        final int total = snap.activeCount;
        int numThreads = Math.min(maxThreads, Math.max(1, total / PHASE1_MIN_CHUNK));

        if (numThreads <= 1) {
            Phase1Slice slice = scanPhase1Range(
                    snap, 0, total, pattern, headerFilter, storedMatcher,
                    initialPosTarget, listener, null, total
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
                    snap, start, end, pattern, headerFilter, storedMatcher,
                    initialPosTarget, listener, processed, total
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

    private Phase1Slice scanPhase1Range(Scid5PackedIndex.Snapshot snap,
                                        int start,
                                        int end,
                                        SearchPattern pattern,
                                        SearchPattern.ScidHeaderFilter headerFilter,
                                        Scid5StoredLine storedMatcher,
                                        boolean initialPosTarget,
                                        ProgressListener listener,
                                        AtomicInteger processed,
                                        int total) {
        Phase1Slice slice = new Phase1Slice();
        int localCount = 0;

        for (int i = start; i < end; i++) {
            if ((localCount % PHASE1_CANCEL_STRIDE == 0) && isCancelled(listener)) {
                break;
            }

            int gameNum = snap.activeGameAt(i);
            localCount++;

            if (headerFilter != null && !headerFilter.matches(snap, gameNum)) {
                localCount = flushPhase1Progress(localCount, processed, total, listener);
                continue;
            }

            Game modGame = snap.getModifiedGame(gameNum);
            if (modGame != null) {
                if (pattern.matchesPositionInGame(modGame)) {
                    slice.instantHits.add(gameNum);
                }
                localCount = flushPhase1Progress(localCount, processed, total, listener);
                continue;
            }

            int flags = snap.flags(gameNum);
            boolean stdStart = (flags & Scid5GameInfo.FLAG_CUSTOM_START) == 0;
            if (stdStart && initialPosTarget) {
                slice.instantHits.add(gameNum);
                localCount = flushPhase1Progress(localCount, processed, total, listener);
                continue;
            }

            int varRating = snap.variationRating(gameNum);
            if (stdStart && storedMatcher != null) {
                int sm = storedMatcher.match(snap.storedLineCode(gameNum));
                if (sm >= 0) {
                    slice.instantHits.add(gameNum);
                    localCount = flushPhase1Progress(localCount, processed, total, listener);
                    continue;
                }
                // Only prune on mainline storedLineCode when game has no variations.
                if (sm == STORED_LINE_NO_MATCH && varRating == 0) {
                    localCount = flushPhase1Progress(localCount, processed, total, listener);
                    continue;
                }
            }

            if (pattern.matchesScidPreFilterPacked(
                    flags,
                    varRating,
                    snap.homePawnCount(gameNum),
                    snap.readHpPacked(gameNum),
                    snap.finalMatSig(gameNum))) {
                slice.candidates.add(gameNum);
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
        if (listener != null && processed != null) {
            int curr = processed.addAndGet(localCount);
            listener.onProgress((int) ((long) curr * PHASE1_PROGRESS_PCT / total));
        }
        return 0;
    }

    private int[] runPhase2(Scid5PackedIndex.Snapshot snap,
                            Scid5PackedIndex.IntList candidates,
                            SearchPattern pattern,
                            Path targetSg5Path,
                            Scid5BlockReader.ReadMode readMode,
                            int maxThreads,
                            ProgressListener listener) {
        final int candCount = candidates.size();
        int numThreads = Math.min(maxThreads, Math.max(1, candCount / PHASE2_MIN_CHUNK));

        if (numThreads <= 1) {
            return scanPhase2Range(
                    snap, candidates, 0, candCount, pattern, targetSg5Path, readMode, listener, null, candCount
            ).toArray();
        }

        int chunkSize = (candCount + numThreads - 1) / numThreads;
        List<Callable<Scid5PackedIndex.IntList>> tasks = new ArrayList<>(numThreads);
        AtomicInteger processed = new AtomicInteger(0);

        for (int t = 0; t < numThreads; t++) {
            final int start = t * chunkSize;
            final int end = Math.min(start + chunkSize, candCount);
            if (start >= end) {
                break;
            }
            tasks.add(() -> scanPhase2Range(
                    snap, candidates, start, end, pattern, targetSg5Path, readMode, listener, processed, candCount
            ));
        }

        Scid5PackedIndex.IntList hits = new Scid5PackedIndex.IntList();
        List<Future<Scid5PackedIndex.IntList>> futures;
        try {
            futures = getSearchPool().invokeAll(tasks);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return hits.toArray();
        }

        // Isolate worker chunk errors so one failed Future never drops later chunks.
        for (Future<Scid5PackedIndex.IntList> f : futures) {
            try {
                hits.addAll(f.get());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception ignored) {
            }
        }
        return hits.toArray();
    }

    private Scid5PackedIndex.IntList scanPhase2Range(Scid5PackedIndex.Snapshot snap,
                                                     Scid5PackedIndex.IntList candidates,
                                                     int start,
                                                     int end,
                                                     SearchPattern pattern,
                                                     Path targetSg5Path,
                                                     Scid5BlockReader.ReadMode readMode,
                                                     ProgressListener listener,
                                                     AtomicInteger processed,
                                                     int totalCandidates) {
        Scid5PackedIndex.IntList localHits = new Scid5PackedIndex.IntList();
        Scid5FastSearchScanner fastScanner = new Scid5FastSearchScanner(pattern);
        FileChannel myChannel = openReadChannel(targetSg5Path);
        Scid5BlockReader reader = (myChannel != null) ? new Scid5BlockReader(myChannel, readMode) : null;
        int localCount = 0;

        try {
            for (int i = start; i < end; i++) {
                if ((localCount % PHASE2_CANCEL_STRIDE == 0) && isCancelled(listener)) {
                    break;
                }

                int gameNum = candidates.get(i);
                if (reader != null) {
                    if (fastScanner.scanPacked(
                            reader,
                            snap.sg5Offset(gameNum),
                            snap.sg5Length(gameNum),
                            snap.variationRating(gameNum))) {
                        localHits.add(gameNum);
                    }
                } else {
                    try {
                        Game g = loadGame(snap.materialize(gameNum));
                        if (g != null && pattern.matchesPositionInGame(g)) {
                            localHits.add(gameNum);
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

    // Merge two ascending-order game number arrays in O(N + M) without re-sorting.
    private static int[] mergeAscendingInts(int[] first, int[] second) {
        if (first.length == 0) {
            return second;
        }
        if (second.length == 0) {
            return first;
        }

        int[] merged = new int[first.length + second.length];
        int i = 0;
        int j = 0;
        int k = 0;
        while (i < first.length && j < second.length) {
            if (first[i] <= second[j]) {
                merged[k++] = first[i++];
            } else {
                merged[k++] = second[j++];
            }
        }
        if (i < first.length) {
            System.arraycopy(first, i, merged, k, first.length - i);
        }
        if (j < second.length) {
            System.arraycopy(second, j, merged, k, second.length - j);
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

    @Override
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
        Scid5PackedIndex.Snapshot snap = packedIndex.getSnapshot();
        Scid5Namebase namebase = snap.namebase;
        int playerCount = namebase.getPlayerCount();
        int total = snap.activeCount;
        if (playerCount <= 0 || total == 0) {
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

        for (int i = 0; i < total; i++) {
            if ((i % PHASE1_CANCEL_STRIDE) == 0) {
                if (isCancelled(listener)) {
                    return new PlayerDirectory(revision, List.of());
                }
                if (listener != null) {
                    listener.onProgress((int) (((long) i * 85L) / total));
                }
            }
            int gameNum = snap.activeGameAt(i);
            int date = snap.gameDate(gameNum);
            PlayerDirectoryScanner.updateIndexedStats(
                    snap.whiteId(gameNum), snap.whiteElo(gameNum), date,
                    counts, peakElos, latestElos, latestEloDates, lastDates
            );
            PlayerDirectoryScanner.updateIndexedStats(
                    snap.blackId(gameNum), snap.blackElo(gameNum), date,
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
        Scid5PackedIndex.Snapshot snap = packedIndex.getSnapshot();
        Scid5Namebase namebase = snap.namebase;
        int playerCount = namebase.getPlayerCount();
        boolean[] idMask = PlayerDirectoryScanner.buildIdMask(targets, playerCount);

        Set<String> fallbackNames = new HashSet<>();
        for (PlayerSummary target : targets) {
            if (target != null && target.getPlayerId() < 0 && !target.getName().isBlank()) {
                fallbackNames.add(target.getName().trim());
            }
        }
        if (!fallbackNames.isEmpty() && playerCount > 0) {
            if (idMask == null) {
                idMask = new boolean[playerCount];
            }
            for (int id = 0; id < playerCount; id++) {
                if (!idMask[id] && fallbackNames.contains(namebase.getPlayer(id).trim())) {
                    idMask[id] = true;
                }
            }
        }

        Scid5PackedIndex.IntList hits = new Scid5PackedIndex.IntList();
        int total = snap.activeCount;
        for (int i = 0; i < total; i++) {
            int gameNum = snap.activeGameAt(i);
            int wid = snap.whiteId(gameNum);
            int bid = snap.blackId(gameNum);
            if (idMask != null
                    && ((wid >= 0 && wid < idMask.length && idMask[wid])
                    || (bid >= 0 && bid < idMask.length && idMask[bid]))) {
                hits.add(gameNum);
                continue;
            }
            if (!fallbackNames.isEmpty()
                    && (wid < 0 || wid >= playerCount || bid < 0 || bid >= playerCount)
                    && (fallbackNames.contains(namebase.getPlayer(wid).trim())
                    || fallbackNames.contains(namebase.getPlayer(bid).trim()))) {
                hits.add(gameNum);
            }
        }
        return snap.viewForRows(hits.toArray());
    }

    private void publish(ChessDatabaseEvent event) {
        for (ChessDatabaseListener listener : List.copyOf(listeners)) {
            listener.onDatabaseChanged(event);
        }
    }
}
