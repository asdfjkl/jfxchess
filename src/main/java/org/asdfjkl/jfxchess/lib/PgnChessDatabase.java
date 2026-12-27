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
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public class PgnChessDatabase implements ChessDatabase {

    private Path path;
    private boolean open;
    private final ArrayList<PgnGameInfo> entries = new ArrayList<>();
    private final Map<UUID, PgnGameInfo> entriesById = new HashMap<>();
    private final ArrayList<GameInfo> searchResults = new ArrayList<>();
    private boolean searchActive;
    private final List<ChessDatabaseListener> listeners = new ArrayList<>();
    private final Map<UUID, String> fingerprints = new HashMap<>();
    private long revision;

    public PgnChessDatabase() {
    }

    public PgnChessDatabase(String filename) throws IOException {
        open(filename);
    }

    @Override
    public void open(String filename) throws IOException {
        Objects.requireNonNull(filename, "filename");
        Path candidatePath = Path.of(filename).toAbsolutePath().normalize();
        if (!Files.exists(candidatePath)) {
            throw new FileNotFoundException("PGN file not found: " + filename);
        }
        this.path = candidatePath;
        this.open = true;
        this.entries.clear();
        this.entriesById.clear();
        this.searchResults.clear();
        this.searchActive = false;
        this.fingerprints.clear();
        this.revision = 0;
        publish(new ChessDatabaseEvent(ChessDatabaseEvent.Type.DATABASE_OPENED, this, revision, null));
    }

    @Override
    public void createNew(String filename) throws IOException {
        Objects.requireNonNull(filename, "filename");
        Path candidatePath = Path.of(filename).toAbsolutePath().normalize();
        Path parent = candidatePath.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.writeString(candidatePath, "", StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        this.path = candidatePath;
        this.open = true;
        this.entries.clear();
        this.entriesById.clear();
        this.searchResults.clear();
        this.searchActive = false;
        this.fingerprints.clear();
        this.revision = 0;
        publish(new ChessDatabaseEvent(ChessDatabaseEvent.Type.DATABASE_OPENED, this, revision, null));
    }

    @Override
    public void close() throws IOException {
        this.open = false;
        this.entries.clear();
        this.entriesById.clear();
        this.searchResults.clear();
        this.searchActive = false;
        this.fingerprints.clear();
    }

    @Override
    public boolean isOpen() {
        return open;
    }

    @Override
    public String getFilename() {
        return path == null ? "" : path.toString();
    }

    @Override
    public Path getPath() {
        return path;
    }

    @Override
    public void scanGames() {
        scanGames(null);
    }

    @Override
    public void scanGames(ProgressListener listener) {
        scanGamesInternal(listener, ChessDatabaseEvent.Type.INDEX_REBUILT, null, null);
    }

    @Override
    public ArrayList<GameInfo> getIndex() {
        return new ArrayList<>(entries);
    }

    @Override
    public List<GameInfo> getIndexView() {
        return Collections.unmodifiableList(entries);
    }

    @Override
    public int getGameCount() {
        return entries.size();
    }

    @Override
    public GameInfo getGameAt(int index) {
        return entries.get(index);
    }

    @Override
    public GameInfo findGameById(UUID id) {
        return entriesById.get(id);
    }

    @Override
    public ArrayList<GameInfo> getSearchResults() {
        return new ArrayList<>(searchResults);
    }

    @Override
    public List<GameInfo> getSearchResultsView() {
        return Collections.unmodifiableList(searchResults);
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
        Objects.requireNonNull(info, "info");
        if (path == null) {
            throw new IOException("PGN database is not open");
        }
        PgnGameInfo pgnInfo = findEntryById(info.getId());
        if (pgnInfo == null) {
            throw new IllegalArgumentException("Game not found in database: " + info.getId());
        }
        return readGameAtOffset(pgnInfo.getOffset());
    }

    // Reuse one lexer and reader across the batch to avoid per-game file opens.
    @Override
    public void forEachGame(List<GameInfo> games,
                            GameVisitor visitor,
                            ProgressListener listener) throws IOException {
        Objects.requireNonNull(games, "games");
        Objects.requireNonNull(visitor, "visitor");
        if (path == null) {
            throw new IOException("PGN database is not open");
        }
        int total = games.size();
        if (total == 0) {
            if (listener != null) {
                listener.onProgress(100);
            }
            return;
        }

        PgnReader reader = new PgnReader();
        int lastPct = -1;
        try (PgnByteLexer lexer = new PgnByteLexer(path.toFile())) {
            for (int i = 0; i < total; i++) {
                if (listener != null && listener.isCancelled()) {
                    return;
                }
                GameInfo info = games.get(i);
                PgnGameInfo pgnInfo = (info != null) ? findEntryById(info.getId()) : null;
                if (pgnInfo == null) {
                    throw new IllegalArgumentException("Game not found in database: "
                            + (info != null ? info.getId() : null));
                }
                lexer.seek(pgnInfo.getOffset());
                visitor.visit(pgnInfo, reader.readGame(lexer));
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

    @Override
    public GameInfo appendGame(Game game) throws IOException {
        Objects.requireNonNull(game, "game");
        if (path == null) {
            throw new IOException("PGN database is not open");
        }
        String gamePgn = new PgnPrinter().printGame(game);
        Files.writeString(path, "\n\n" + gamePgn + "\n\n", StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);

        List<GameInfo> previousEntries = new ArrayList<>(entries);
        scanGamesInternal(null, ChessDatabaseEvent.Type.GAME_APPENDED, null, previousEntries);
        if (entries.isEmpty()) {
            throw new IOException("Appended game could not be found while rescanning " + path);
        }
        return entries.get(entries.size() - 1);
    }

    @Override
    public void importGames(ChessDatabase sourceDatabase, List<GameInfo> gamesToImport, ProgressListener listener) throws IOException {
        Objects.requireNonNull(sourceDatabase, "sourceDatabase");
        Objects.requireNonNull(gamesToImport, "gamesToImport");
        if (path == null || !open) {
            throw new IOException("PGN database is not open");
        }
        if (gamesToImport.isEmpty()) {
            if (listener != null) {
                listener.onProgress(100);
            }
            return;
        }

        ArrayList<GameInfo> importedEntries = new ArrayList<>();
        int total = gamesToImport.size();
        long currentTargetOffset;
        if (Files.exists(path)) {
            currentTargetOffset = Files.size(path);
        } else {
            currentTargetOffset = 0;
        }

        if (sourceDatabase instanceof PgnChessDatabase pgnSource) {
            Path sourcePath = pgnSource.getPath();
            if (sourcePath == null || !pgnSource.isOpen()) {
                throw new IOException("Source PGN database is not open");
            }
            long sourceFileSize = Files.size(sourcePath);
            ArrayList<GameInfo> sourceEntries = pgnSource.getIndex();
            Map<UUID, Long> endOffsets = new HashMap<>();
            for (int i = 0; i < sourceEntries.size(); i++) {
                GameInfo current = sourceEntries.get(i);
                long endOffset;
                if (i + 1 < sourceEntries.size() && sourceEntries.get(i + 1) instanceof PgnGameInfo nextPgn) {
                    endOffset = nextPgn.getOffset();
                } else {
                    endOffset = sourceFileSize;
                }
                endOffsets.put(current.getId(), endOffset);
            }

            byte[] buffer = new byte[65536];
            try (RandomAccessFile raf = new RandomAccessFile(sourcePath.toFile(), "r");
                 OutputStream fileOut = Files.newOutputStream(path, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                 BufferedOutputStream out = new BufferedOutputStream(fileOut, 65536)) {

                if (currentTargetOffset > 0) {
                    out.write('\n');
                    currentTargetOffset += 1;
                }

                for (int i = 0; i < total; i++) {
                    if (listener != null && listener.isCancelled()) {
                        break;
                    }
                    GameInfo info = gamesToImport.get(i);
                    PgnGameInfo srcPgn = (info != null) ? pgnSource.findEntryById(info.getId()) : null;
                    if (srcPgn != null) {
                        long startOffset = srcPgn.getOffset();
                        Long endOffsetObj = endOffsets.get(srcPgn.getId());
                        long endOffset;
                        if (endOffsetObj != null) {
                            endOffset = endOffsetObj;
                        } else {
                            endOffset = sourceFileSize;
                        }
                        long remaining = endOffset - startOffset;
                        if (remaining > 0) {
                            long gameTargetOffset = currentTargetOffset;
                            raf.seek(startOffset);
                            byte lastByte = '\n';
                            while (remaining > 0) {
                                int toRead = (int) Math.min(buffer.length, remaining);
                                int read = raf.read(buffer, 0, toRead);
                                if (read <= 0) {
                                    break;
                                }
                                out.write(buffer, 0, read);
                                lastByte = buffer[read - 1];
                                currentTargetOffset += read;
                                remaining -= read;
                            }
                            if (lastByte != '\n') {
                                out.write('\n');
                                currentTargetOffset += 1;
                            }
                            out.write('\n');
                            currentTargetOffset += 1;

                            PgnGameInfo newEntry = new PgnGameInfo(UUID.randomUUID());
                            newEntry.setOffset(gameTargetOffset);
                            newEntry.setEvent(srcPgn.getEvent());
                            newEntry.setSite(srcPgn.getSite());
                            newEntry.setDate(srcPgn.getDate());
                            newEntry.setRound(srcPgn.getRound());
                            newEntry.setWhite(srcPgn.getWhite());
                            newEntry.setBlack(srcPgn.getBlack());
                            newEntry.setResult(srcPgn.getResult());
                            newEntry.setEco(srcPgn.getEco());
                            newEntry.setWhiteElo(srcPgn.getWhiteElo());
                            newEntry.setBlackElo(srcPgn.getBlackElo());
                            newEntry.markValid();

                            entries.add(newEntry);
                            entriesById.put(newEntry.getId(), newEntry);
                            String sourceFp = pgnSource.fingerprints.get(srcPgn.getId());
                            if (sourceFp != null) {
                                fingerprints.put(newEntry.getId(), sourceFp);
                            }
                            importedEntries.add(newEntry);
                        }
                    }
                    if (listener != null && (i % 50 == 0 || i == total - 1)) {
                        int percent = (int) (((long) (i + 1) * 100) / total);
                        listener.onProgress(percent);
                    }
                }
                out.flush();
            }

            // Compute full-content fingerprints for entries missing from the source cache.
            for (GameInfo imported : importedEntries) {
                if (!(imported instanceof PgnGameInfo pgnImported)
                        || fingerprints.containsKey(pgnImported.getId())) {
                    continue;
                }
                fingerprints.put(pgnImported.getId(), fingerprint(pgnImported));
            }
        } else {
            PgnPrinter printer = new PgnPrinter();
            byte[] doubleNewline = "\n\n".getBytes(StandardCharsets.UTF_8);
            try (OutputStream fileOut = Files.newOutputStream(path, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                 BufferedOutputStream out = new BufferedOutputStream(fileOut, 65536)) {

                if (currentTargetOffset > 0) {
                    out.write('\n');
                    currentTargetOffset += 1;
                }

                for (int i = 0; i < total; i++) {
                    if (listener != null && listener.isCancelled()) {
                        break;
                    }
                    GameInfo info = gamesToImport.get(i);
                    Game game = sourceDatabase.loadGame(info);
                    if (game != null) {
                        String gamePgn = printer.printGame(game);
                        byte[] pgnBytes = gamePgn.getBytes(StandardCharsets.UTF_8);
                        long gameTargetOffset = currentTargetOffset;

                        out.write(pgnBytes);
                        out.write(doubleNewline);
                        currentTargetOffset += pgnBytes.length + doubleNewline.length;

                        PgnGameInfo newEntry = new PgnGameInfo(UUID.randomUUID());
                        newEntry.setOffset(gameTargetOffset);
                        newEntry.setEvent(info.getEvent());
                        newEntry.setSite(info.getSite());
                        newEntry.setDate(info.getDate());
                        newEntry.setRound(info.getRound());
                        newEntry.setWhite(info.getWhite());
                        newEntry.setBlack(info.getBlack());
                        newEntry.setResult(info.getResult());
                        newEntry.setEco(info.getEco());
                        newEntry.setWhiteElo(info.getWhiteElo());
                        newEntry.setBlackElo(info.getBlackElo());
                        newEntry.markValid();

                        entries.add(newEntry);
                        entriesById.put(newEntry.getId(), newEntry);
                        fingerprints.put(newEntry.getId(), gamePgn);
                        importedEntries.add(newEntry);
                    }
                    if (listener != null && (i % 50 == 0 || i == total - 1)) {
                        int percent = (int) (((long) (i + 1) * 100) / total);
                        listener.onProgress(percent);
                    }
                }
                out.flush();
            }
        }

        if (!importedEntries.isEmpty()) {
            revision++;
            publish(new ChessDatabaseEvent(ChessDatabaseEvent.Type.GAME_APPENDED, this, revision, importedEntries));
        }
    }

    public GameInfo writeSingleGame(Game game) throws IOException {
        Objects.requireNonNull(game, "game");
        if (path == null) {
            throw new IOException("PGN database is not open");
        }
        String gamePgn = new PgnPrinter().printGame(game);
        Files.writeString(path, gamePgn + "\n", StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
        scanGames();
        if (entries.isEmpty()) {
            throw new IOException("Saved game could not be found in " + path);
        }
        return entries.get(0);
    }

    @Override
    public void replaceGame(Game newGame, GameInfo currentGameInfo) throws IOException {
        replaceGame(newGame, currentGameInfo, null);
    }

    @Override
    public void replaceGame(Game newGame, GameInfo currentGameInfo, ProgressListener listener)
            throws IOException {
        Objects.requireNonNull(newGame, "newGame");
        Objects.requireNonNull(currentGameInfo, "currentGameInfo");
        if (path == null) {
            throw new IOException("PGN database is not open");
        }
        PgnGameInfo pgnInfo = findEntryById(currentGameInfo.getId());
        if (pgnInfo == null) {
            throw new IllegalArgumentException("Game not found in database: " + currentGameInfo.getId());
        }
        int index = entries.indexOf(pgnInfo);
        long startOffset = pgnInfo.getOffset();
        long endOffset = (index + 1 < entries.size())
                ? entries.get(index + 1).getOffset()
                : Files.size(path);

        String gamePgn = new PgnPrinter().printGame(newGame);
        replaceRange(startOffset, endOffset, "\n" + gamePgn + "\n\n");
        scanGamesInternal(listener, ChessDatabaseEvent.Type.GAME_REPLACED, pgnInfo.getId(), null);
    }

    @Override
    public void deleteGame(GameInfo info) throws IOException {
        deleteGame(info, null);
    }

    @Override
    public void deleteGame(GameInfo info, ProgressListener listener) throws IOException {
        Objects.requireNonNull(info, "info");
        if (path == null) {
            throw new IOException("PGN database is not open");
        }
        PgnGameInfo pgnInfo = findEntryById(info.getId());
        if (pgnInfo == null) {
            throw new IllegalArgumentException("Game not found in database: " + info.getId());
        }
        int index = entries.indexOf(pgnInfo);
        long startOffset = pgnInfo.getOffset();
        long endOffset = (index + 1 < entries.size())
                ? entries.get(index + 1).getOffset()
                : Files.size(path);

        replaceRange(startOffset, endOffset, "");
        searchResults.removeIf(g -> g != null && pgnInfo.getId().equals(g.getId()));
        scanGamesInternal(listener, ChessDatabaseEvent.Type.GAME_DELETED, null, null,
                Set.of(pgnInfo.getId()));
    }

    @Override
    public void deleteGames(List<GameInfo> infos, ProgressListener listener) throws IOException {
        Objects.requireNonNull(infos, "infos");
        if (path == null) {
            throw new IOException("PGN database is not open");
        }
        if (infos.isEmpty()) {
            if (listener != null) {
                listener.onProgress(100);
            }
            return;
        }
        if (infos.size() == 1) {
            deleteGame(infos.get(0), listener);
            return;
        }

        // Resolve all target entries and compute non-overlapping byte ranges to omit in one rewrite.
        long fileSize = Files.size(path);
        Set<UUID> deletedIds = new HashSet<>();
        List<long[]> rangesToRemove = new ArrayList<>();

        for (GameInfo info : infos) {
            if (info == null) {
                continue;
            }
            PgnGameInfo pgnInfo = findEntryById(info.getId());
            if (pgnInfo == null) {
                throw new IllegalArgumentException("Game not found in database: " + info.getId());
            }
            if (!deletedIds.add(pgnInfo.getId())) {
                continue;
            }
            int index = entries.indexOf(pgnInfo);
            long startOffset = pgnInfo.getOffset();
            long endOffset = (index + 1 < entries.size())
                    ? entries.get(index + 1).getOffset()
                    : fileSize;
            rangesToRemove.add(new long[]{startOffset, endOffset});
        }

        if (rangesToRemove.isEmpty()) {
            if (listener != null) {
                listener.onProgress(100);
            }
            return;
        }

        rangesToRemove.sort(Comparator.comparingLong(r -> r[0]));
        removeRanges(rangesToRemove, fileSize);
        searchResults.removeIf(g -> g != null && deletedIds.contains(g.getId()));
        scanGamesInternal(listener, ChessDatabaseEvent.Type.GAME_DELETED, null, null, deletedIds);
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
        if (entries.isEmpty() || (!pattern.isSearchGameData() && !pattern.isSearchPosition())) {
            searchResults.clear();
            searchActive = true;
            return;
        }

        // Collect hits locally so a cancelled search never overwrites searchResults or searchActive.
        ArrayList<GameInfo> hits = new ArrayList<>();

        if (!pattern.isSearchPosition()) {
            // Header-only search: fast in-memory scan
            for (int i = 0; i < entries.size(); i++) {
                if (isCancelled(listener)) {
                    return;
                }
                PgnGameInfo entry = entries.get(i);
                if (pattern.matchesHeader(entry)) {
                    hits.add(entry);
                }
                if (listener != null && (i % 10000 == 0)) {
                    listener.onProgress((int) ((long) i * 100 / entries.size()));
                }
            }
            if (isCancelled(listener)) {
                return;
            }
            searchResults.clear();
            searchResults.addAll(hits);
            searchActive = true;
            return;
        }

        // Position search: use streaming scanGame with persistent lexer and early-exit consumer
        if (path == null) {
            searchResults.clear();
            searchActive = true;
            return;
        }

        PgnReader reader = new PgnReader();
        final class PosConsumer implements PgnGameConsumer {
            boolean matched = false;

            void reset() {
                matched = false;
            }

            @Override
            public boolean onGameStart(Board rootBoard) {
                if (pattern.matchesBoard(rootBoard)) {
                    matched = true;
                    return false; // Early exit!
                }
                return true;
            }

            @Override
            public boolean onMove(Board board, Move move, int ply, boolean isMainline) {
                if (pattern.matchesBoard(board)) {
                    matched = true;
                    return false; // Early exit!
                }
                return true;
            }
        }

        PosConsumer consumer = new PosConsumer();
        try (PgnByteLexer lexer = new PgnByteLexer(path.toFile())) {
            for (int i = 0; i < entries.size(); i++) {
                if (isCancelled(listener)) {
                    return;
                }
                PgnGameInfo entry = entries.get(i);
                if (pattern.isSearchGameData() && !pattern.matchesHeader(entry)) {
                    continue;
                }
                try {
                    lexer.seek(entry.getOffset());
                    consumer.reset();
                    reader.scanGame(lexer, consumer);
                    if (!consumer.matched) {
                        continue;
                    }
                } catch (Exception e) {
                    continue;
                }
                hits.add(entry);
                if (listener != null && (i % 50 == 0)) {
                    listener.onProgress((int) ((long) i * 100 / entries.size()));
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
        if (isCancelled(listener)) {
            return;
        }
        searchResults.clear();
        searchResults.addAll(hits);
        searchActive = true;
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

    private void scanGamesInternal(ProgressListener listener,
                                    ChessDatabaseEvent.Type eventType,
                                    UUID forcedAffectedId,
                                    List<GameInfo> knownUnchangedGames) {
        scanGamesInternal(listener, eventType, forcedAffectedId, knownUnchangedGames, Collections.emptySet());
    }

    private void scanGamesInternal(ProgressListener listener,
                                    ChessDatabaseEvent.Type eventType,
                                    UUID forcedAffectedId,
                                    List<GameInfo> knownUnchangedGames,
                                    Set<UUID> excludedIds) {
        if (path == null) {
            return;
        }
        // Only standalone rescans may abort; post-write rescans must finish to keep offsets in sync.
        boolean allowCancel = (eventType == ChessDatabaseEvent.Type.INDEX_REBUILT);
        if (allowCancel && isCancelled(listener)) {
            return;
        }

        ArrayList<PgnGameInfo> scannedEntries = new ArrayList<>();
        File file = path.toFile();
        long fileSize = file.length();
        long gamesRead = 0;

        try (PgnByteLexer lexer = new PgnByteLexer(file)) {
            int tkn;
            PgnGameInfo current = null;

            while ((tkn = lexer.nextToken()) != PgnByteLexer.TOKEN_EOF) {
                if (allowCancel && isCancelled(listener)) {
                    return;
                }

                if (tkn == PgnByteLexer.TOKEN_TAG) {
                    if (current == null) {
                        current = new PgnGameInfo();
                        current.setOffset(lexer.getTagStartOffset());
                    }
                    String tag = lexer.getTagName();
                    String value = lexer.getTagValue();
                    if (tag.equals("Event")) {
                        current.setEvent(value);
                        current.markValid();
                    } else if (tag.equals("Site")) {
                        current.setSite(value);
                        current.markValid();
                    } else if (tag.equals("Round")) {
                        current.setRound(value);
                        current.markValid();
                    } else if (tag.equals("White")) {
                        current.setWhite(value);
                        current.markValid();
                    } else if (tag.equals("Black")) {
                        current.setBlack(value);
                        current.markValid();
                    } else if (tag.equals("Result")) {
                        current.setResult(value);
                        current.markValid();
                    } else if (tag.equals("Date")) {
                        current.setDate(value);
                        current.markValid();
                    } else if (tag.equals("ECO")) {
                        current.setEco(value);
                        current.markValid();
                    } else if (tag.equals("WhiteElo")) {
                        current.setWhiteElo(value);
                        current.markValid();
                    } else if (tag.equals("BlackElo")) {
                        current.setBlackElo(value);
                        current.markValid();
                    }
                } else {
                    // Non-tag token encountered: header block is complete!
                    if (current != null) {
                        gamesRead++;
                        if (gamesRead > 10000) {
                            if (listener != null && fileSize > 0) {
                                int percent = (int) (current.getOffset() * 100 / fileSize);
                                listener.onProgress(percent);
                            }
                            gamesRead = 0;
                        }
                        if (current.isValid()) {
                            scannedEntries.add(current);
                        }
                        current = null;
                    }

                    // Fast-skip movetext straight to the next game's first tag!
                    int nextTkn = lexer.skipToNextTag();
                    if (nextTkn == PgnByteLexer.TOKEN_TAG) {
                        lexer.pushBackToken();
                    }
                }
            }

            if (current != null && current.isValid()) {
                scannedEntries.add(current);
            }
        } catch (IOException e) {
            e.printStackTrace();
        }

        if (allowCancel && isCancelled(listener)) {
            return;
        }

        rebuildEntries(scannedEntries, eventType, forcedAffectedId, knownUnchangedGames, excludedIds);
    }

    private static boolean isCancelled(ProgressListener listener) {
        return listener != null && listener.isCancelled();
    }

    private void rebuildEntries(ArrayList<PgnGameInfo> scannedEntries,
                                ChessDatabaseEvent.Type eventType,
                                UUID forcedAffectedId,
                                List<GameInfo> knownUnchangedGames,
                                Set<UUID> excludedIds) {
        // Keep the replaced game's UUID at its index only on GAME_REPLACED.
        int forcedIndex = -1;
        if (eventType == ChessDatabaseEvent.Type.GAME_REPLACED && forcedAffectedId != null) {
            for (int i = 0; i < entries.size(); i++) {
                if (entries.get(i).getId().equals(forcedAffectedId)) {
                    forcedIndex = i;
                    break;
                }
            }
        }

        ArrayList<String> scannedFingerprints = new ArrayList<>();
        for (PgnGameInfo entry : scannedEntries) {
            scannedFingerprints.add(fingerprint(entry));
        }

        Map<String, ArrayDeque<UUID>> existingIdsByFingerprint = new HashMap<>();
        for (PgnGameInfo existing : entries) {
            if (existing.getId().equals(forcedAffectedId) || excludedIds.contains(existing.getId())) {
                continue;
            }
            existingIdsByFingerprint
                    .computeIfAbsent(fingerprints.get(existing.getId()), ignored -> new ArrayDeque<>())
                    .addLast(existing.getId());
        }

        ArrayList<PgnGameInfo> rebuilt = new ArrayList<>();
        Map<UUID, PgnGameInfo> rebuiltById = new HashMap<>();
        Map<UUID, String> rebuiltFingerprints = new HashMap<>();

        for (int i = 0; i < scannedEntries.size(); i++) {
            PgnGameInfo scanned = scannedEntries.get(i);
            String fp = scannedFingerprints.get(i);
            ArrayDeque<UUID> matchingIds = existingIdsByFingerprint.get(fp);

            UUID id;
            if (eventType == ChessDatabaseEvent.Type.GAME_REPLACED
                    && i == forcedIndex
                    && forcedAffectedId != null) {
                id = forcedAffectedId;
            } else if (matchingIds != null && !matchingIds.isEmpty()) {
                id = matchingIds.removeFirst();
            } else {
                id = UUID.randomUUID();
            }

            PgnGameInfo rebuiltEntry = new PgnGameInfo(id);
            rebuiltEntry.setOffset(scanned.getOffset());
            rebuiltEntry.setEvent(scanned.getEvent());
            rebuiltEntry.setSite(scanned.getSite());
            rebuiltEntry.setDate(scanned.getDate());
            rebuiltEntry.setRound(scanned.getRound());
            rebuiltEntry.setWhite(scanned.getWhite());
            rebuiltEntry.setBlack(scanned.getBlack());
            rebuiltEntry.setResult(scanned.getResult());
            rebuiltEntry.setEco(scanned.getEco());
            rebuiltEntry.setWhiteElo(scanned.getWhiteElo());
            rebuiltEntry.setBlackElo(scanned.getBlackElo());
            if (scanned.isValid()) {
                rebuiltEntry.markValid();
            }

            rebuilt.add(rebuiltEntry);
            rebuiltById.put(id, rebuiltEntry);
            rebuiltFingerprints.put(id, fp);
        }

        List<GameInfo> affectedGames = determineAffectedGames(
                eventType, rebuilt, forcedAffectedId, knownUnchangedGames, excludedIds);
        entries.clear();
        entries.addAll(rebuilt);
        entriesById.clear();
        entriesById.putAll(rebuiltById);
        fingerprints.clear();
        fingerprints.putAll(rebuiltFingerprints);
        if (searchActive) {
            remapSearchResults();
        }
        revision++;

        publish(new ChessDatabaseEvent(eventType, this, revision, affectedGames));
    }

    private List<GameInfo> determineAffectedGames(ChessDatabaseEvent.Type eventType,
                                                  List<PgnGameInfo> rebuilt,
                                                  UUID forcedAffectedId,
                                                  List<GameInfo> knownUnchangedGames,
                                                  Set<UUID> excludedIds) {
        ArrayList<GameInfo> affected = new ArrayList<>();
        if (eventType == ChessDatabaseEvent.Type.GAME_DELETED
                && excludedIds != null
                && !excludedIds.isEmpty()) {
            // Return pre-deletion entries directly so listeners receive deleted UUIDs and metadata.
            for (PgnGameInfo oldG : entries) {
                if (excludedIds.contains(oldG.getId())) {
                    affected.add(oldG);
                }
            }
            return affected;
        }

        if (forcedAffectedId != null) {
            for (PgnGameInfo g : rebuilt) {
                if (g.getId().equals(forcedAffectedId)) {
                    affected.add(g);
                    return affected;
                }
            }
            for (PgnGameInfo oldG : entries) {
                if (oldG.getId().equals(forcedAffectedId)) {
                    affected.add(oldG);
                    return affected;
                }
            }
            return affected;
        }

        if (knownUnchangedGames != null) {
            Map<UUID, GameInfo> known = new HashMap<>();
            for (GameInfo info : knownUnchangedGames) {
                known.put(info.getId(), info);
            }
            for (PgnGameInfo g : rebuilt) {
                if (!known.containsKey(g.getId())) {
                    affected.add(g);
                }
            }
            return affected;
        }

        Map<UUID, PgnGameInfo> rebuiltMap = new HashMap<>();
        for (PgnGameInfo g : rebuilt) {
            rebuiltMap.put(g.getId(), g);
        }

        for (PgnGameInfo oldG : entries) {
            if (!rebuiltMap.containsKey(oldG.getId())) {
                affected.add(oldG);
            }
        }
        for (PgnGameInfo newG : rebuilt) {
            boolean existed = false;
            for (PgnGameInfo oldG : entries) {
                if (oldG.getId().equals(newG.getId())) {
                    existed = true;
                    break;
                }
            }
            if (!existed) {
                affected.add(newG);
            }
        }
        return affected;
    }

    private String fingerprint(PgnGameInfo entry) {
        try {
            return new PgnPrinter().printGame(readGameAtOffset(entry.getOffset()));
        } catch (IOException exception) {
            return headerSignature(entry);
        }
    }

    private String headerSignature(PgnGameInfo entry) {
        return String.join("\u0000",
                entry.getEvent(),
                entry.getSite(),
                entry.getDate(),
                entry.getRound(),
                entry.getWhite(),
                entry.getWhiteElo(),
                entry.getBlack(),
                entry.getBlackElo(),
                entry.getResult()
        );
    }

    private void replaceRange(long startOffset, long endOffset, String replacement)
            throws IOException {
        long fileSize = Files.size(path);
        if (startOffset < 0 || endOffset < startOffset || endOffset > fileSize) {
            throw new IllegalArgumentException("Invalid PGN game range: [" + startOffset + ", " + endOffset + "]");
        }
        Path parent = path.getParent();
        Path temporaryPath = Files.createTempFile(parent == null ? Path.of(".") : parent,
                "jfxchess-pgn-", ".tmp");
        try {
            byte[] content = Files.readAllBytes(path);
            try (var output = Files.newOutputStream(temporaryPath,
                    StandardOpenOption.TRUNCATE_EXISTING)) {
                output.write(content, 0, (int) startOffset);
                output.write(replacement.getBytes(StandardCharsets.UTF_8));
                output.write(content, (int) endOffset, content.length - (int) endOffset);
            }
            moveReplacement(temporaryPath);
        } finally {
            Files.deleteIfExists(temporaryPath);
        }
    }

    private void removeRanges(List<long[]> sortedRanges, long fileSize) throws IOException {
        Path parent = path.getParent();
        Path temporaryPath = Files.createTempFile(parent == null ? Path.of(".") : parent,
                "jfxchess-pgn-", ".tmp");
        try {
            byte[] content = Files.readAllBytes(path);
            try (var output = Files.newOutputStream(temporaryPath,
                    StandardOpenOption.TRUNCATE_EXISTING)) {
                long cursor = 0;
                for (long[] range : sortedRanges) {
                    long start = range[0];
                    long end = range[1];
                    if (start < cursor || end < start || end > fileSize) {
                        throw new IllegalArgumentException(
                                "Invalid PGN game range: [" + start + ", " + end + "]");
                    }
                    if (start > cursor) {
                        output.write(content, (int) cursor, (int) (start - cursor));
                    }
                    cursor = end;
                }
                if (cursor < content.length) {
                    output.write(content, (int) cursor, content.length - (int) cursor);
                }
            }
            moveReplacement(temporaryPath);
        } finally {
            Files.deleteIfExists(temporaryPath);
        }
    }

    private void moveReplacement(Path temporaryPath) throws IOException {
        try {
            Files.move(temporaryPath, path, StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(temporaryPath, path, StandardCopyOption.REPLACE_EXISTING);
        } catch (AccessDeniedException exception) {
            Files.copy(temporaryPath, path, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    // Resolve the canonical live entry by UUID instead of trusting caller offsets.
    private PgnGameInfo findEntryById(UUID id) {
        if (id == null) {
            return null;
        }
        return entriesById.get(id);
    }

    private Game readGameAtOffset(long offset) throws IOException {
        try (PgnByteLexer lexer = new PgnByteLexer(path.toFile())) {
            lexer.seek(offset);
            return new PgnReader().readGame(lexer);
        }
    }

    // Rebind active search hits to fresh canonical entries and drop deleted UUIDs.
    private void remapSearchResults() {
        ArrayList<GameInfo> remapped = new ArrayList<>(searchResults.size());
        for (GameInfo result : searchResults) {
            if (result == null) {
                continue;
            }
            PgnGameInfo live = entriesById.get(result.getId());
            if (live != null) {
                remapped.add(live);
            }
        }
        searchResults.clear();
        searchResults.addAll(remapped);
    }

    private void publish(ChessDatabaseEvent event) {
        for (ChessDatabaseListener listener : List.copyOf(listeners)) {
            listener.onDatabaseChanged(event);
        }
    }
}
