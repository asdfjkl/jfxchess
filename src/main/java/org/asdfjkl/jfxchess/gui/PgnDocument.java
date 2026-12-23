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

package org.asdfjkl.jfxchess.gui;

import org.asdfjkl.jfxchess.lib.Game;
import org.asdfjkl.jfxchess.lib.PgnByteLexer;
import org.asdfjkl.jfxchess.lib.PgnGameInfo;
import org.asdfjkl.jfxchess.lib.PgnPrinter;
import org.asdfjkl.jfxchess.lib.PgnReader;
import org.asdfjkl.jfxchess.lib.ProgressListener;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.AccessDeniedException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class PgnDocument {

    private static final String TEMP_FILE_PREFIX = "jfxchess-pgn-";
    private static final String TEMP_FILE_SUFFIX = ".tmp";
    private static final int PROGRESS_BATCH_SIZE = 10000;

    private final Path path;
    private final PgnReader reader;
    private final Map<PgnGameId, PgnGameInfo> entries = new LinkedHashMap<>();
    private final Map<PgnGameId, String> fingerprints = new HashMap<>();
    private final ArrayList<PgnDocumentListener> listeners = new ArrayList<>();
    private long revision;

    public PgnDocument(Path path, PgnReader reader) {
        this.path = Objects.requireNonNull(path, "path").toAbsolutePath().normalize();
        this.reader = Objects.requireNonNull(reader, "reader");
    }

    public Path getPath() {
        return path;
    }

    public long getRevision() {
        return revision;
    }

    public List<PgnGameId> getGameIds() {
        return List.copyOf(entries.keySet());
    }

    public ArrayList<PgnGameInfo> getEntries() {
        return new ArrayList<>(entries.values());
    }

    public PgnGameId getGameIdAt(int index) {
        if (index < 0 || index >= entries.size()) {
            throw new IndexOutOfBoundsException("game index is outside this document");
        }
        return getGameIds().get(index);
    }

    public PgnGameId getGameId(PgnGameInfo gameInfo) {
        Objects.requireNonNull(gameInfo, "gameInfo");
        for (Map.Entry<PgnGameId, PgnGameInfo> entry : entries.entrySet()) {
            if (entry.getValue() == gameInfo || entry.getValue().equals(gameInfo)) {
                return entry.getKey();
            }
        }
        throw new IllegalArgumentException("game is not in this document");
    }

    public int indexOf(PgnGameId gameId) {
        return getGameIds().indexOf(gameId);
    }

    public void reload() throws IOException {
        reload(null);
    }

    public void reload(ProgressListener progressListener) throws IOException {
        rebuild(PgnDocumentEvent.Type.DOCUMENT_RELOADED, null, null, progressListener);
    }

    public Game loadGame(PgnGameId gameId) throws IOException {
        PgnGameInfo entry = entries.get(gameId);
        if (entry == null) {
            throw new IllegalArgumentException("game is not in this document");
        }
        return loadGame(entry);
    }

    public PgnGameId appendGame(Game game) throws IOException {
        Objects.requireNonNull(game, "game");
        String gamePgn = new PgnPrinter().printGame(game);
        Files.writeString(path, "\n\n" + gamePgn + "\n\n", StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);

        List<PgnGameId> previousIds = getGameIds();
        rebuild(PgnDocumentEvent.Type.GAMES_INSERTED, null, previousIds, null);
        if (entries.size() <= previousIds.size()) {
            throw new IOException("appended game could not be found while rescanning " + path);
        }
        return getGameIdAt(entries.size() - 1);
    }

    // Write to a sibling temp file and move into place to avoid partial-write corruption.
    public PgnGameId writeSingleGame(Game game) throws IOException {
        Objects.requireNonNull(game, "game");
        String content = new PgnPrinter().printGame(game) + "\n";
        Path temporaryPath = createTempFile();
        try {
            Files.writeString(temporaryPath, content, StandardCharsets.UTF_8,
                    StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
            moveReplacement(temporaryPath);
        } finally {
            Files.deleteIfExists(temporaryPath);
        }
        rebuild(PgnDocumentEvent.Type.DOCUMENT_RELOADED, null, null, null);
        if (entries.size() != 1) {
            throw new IOException("saved game could not be found while rescanning " + path);
        }
        return getGameIdAt(0);
    }

    public void replaceGame(PgnGameId gameId, String gamePgn) throws IOException {
        Objects.requireNonNull(gamePgn, "gamePgn");
        int index = indexOfRequired(gameId);
        PgnGameInfo currentEntry = entries.get(gameId);
        long startOffset = currentEntry.getOffset();
        long endOffset = index + 1 < entries.size()
                ? getEntries().get(index + 1).getOffset()
                : Files.size(path);
        replaceRange(startOffset, endOffset, "\n" + gamePgn + "\n\n");
        rebuild(PgnDocumentEvent.Type.GAME_REPLACED, gameId, null, null);
    }

    public void deleteGame(PgnGameId gameId) throws IOException {
        int index = indexOfRequired(gameId);
        PgnGameInfo currentEntry = entries.get(gameId);
        long startOffset = currentEntry.getOffset();
        long endOffset = index + 1 < entries.size()
                ? getEntries().get(index + 1).getOffset()
                : Files.size(path);
        replaceRange(startOffset, endOffset, "");
        rebuild(PgnDocumentEvent.Type.GAME_DELETED, gameId, null, null);
    }

    public void addListener(PgnDocumentListener listener) {
        listeners.add(Objects.requireNonNull(listener, "listener"));
    }

    public void removeListener(PgnDocumentListener listener) {
        listeners.remove(listener);
    }

    private Game loadGame(PgnGameInfo entry) throws IOException {
        try (PgnByteLexer file = new PgnByteLexer(path.toFile())) {
            file.seek(entry.getOffset());
            return reader.readGame(file);
        }
    }

    private int indexOfRequired(PgnGameId gameId) {
        int index = indexOf(gameId);
        if (index < 0) {
            throw new IllegalArgumentException("game is not in this document");
        }
        return index;
    }

    // Stream prefix, replacement bytes, and suffix via FileChannel with pure long offsets.
    private void replaceRange(long startOffset, long endOffset, String replacement)
            throws IOException {
        long fileSize = Files.size(path);
        if (startOffset < 0 || endOffset < startOffset || endOffset > fileSize) {
            throw new IllegalArgumentException("invalid PGN game range");
        }
        Path temporaryPath = createTempFile();
        try {
            byte[] replacementBytes = replacement.getBytes(StandardCharsets.UTF_8);
            try (FileChannel source = FileChannel.open(path, StandardOpenOption.READ);
                 FileChannel target = FileChannel.open(temporaryPath,
                         StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
                long sourceSize = source.size();
                if (endOffset > sourceSize) {
                    throw new IOException("PGN file shrank before streaming range");
                }
                copyRange(source, target, 0L, startOffset);
                writeBuffer(target, ByteBuffer.wrap(replacementBytes));
                copyRange(source, target, endOffset, sourceSize - endOffset);
            }
            moveReplacement(temporaryPath);
        } finally {
            Files.deleteIfExists(temporaryPath);
        }
    }

    private Path createTempFile() throws IOException {
        Path parent = path.getParent();
        Path tempDir = parent == null ? Path.of(".") : parent;
        return Files.createTempFile(tempDir, TEMP_FILE_PREFIX, TEMP_FILE_SUFFIX);
    }

    private void copyRange(FileChannel source,
                           FileChannel target,
                           long startOffset,
                           long length) throws IOException {
        long position = startOffset;
        long remaining = length;
        while (remaining > 0) {
            long transferred = source.transferTo(position, remaining, target);
            if (transferred <= 0) {
                throw new IOException("unexpected EOF while streaming " + path);
            }
            position += transferred;
            remaining -= transferred;
        }
    }

    private void writeBuffer(FileChannel target, ByteBuffer buffer) throws IOException {
        while (buffer.hasRemaining()) {
            target.write(buffer);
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

    // Scan into local maps and swap into fields only after scanning succeeds.
    private void rebuild(PgnDocumentEvent.Type type,
                         PgnGameId forcedAffectedId,
                         List<PgnGameId> knownUnchangedIds,
                         ProgressListener progressListener) throws IOException {
        ArrayList<PgnGameInfo> scannedEntries = scanEntries(progressListener);
        int forcedIndex = resolveForcedIndex(type, forcedAffectedId, scannedEntries.size());

        ArrayList<String> scannedFingerprints = new ArrayList<>(scannedEntries.size());
        for (PgnGameInfo entry : scannedEntries) {
            scannedFingerprints.add(fingerprint(entry));
        }

        Map<String, ArrayDeque<PgnGameId>> existingIdsByFingerprint = new HashMap<>();
        for (PgnGameId existingId : entries.keySet()) {
            if (existingId.equals(forcedAffectedId)) {
                continue;
            }
            existingIdsByFingerprint
                    .computeIfAbsent(fingerprints.get(existingId), ignored -> new ArrayDeque<>())
                    .addLast(existingId);
        }

        Map<PgnGameId, PgnGameInfo> rebuiltEntries = new LinkedHashMap<>();
        Map<PgnGameId, String> rebuiltFingerprints = new HashMap<>();
        for (int index = 0; index < scannedEntries.size(); index++) {
            String fingerprint = scannedFingerprints.get(index);
            ArrayDeque<PgnGameId> matchingIds =
                    existingIdsByFingerprint.get(fingerprint);
            PgnGameId id;
            if (index == forcedIndex) {
                id = forcedAffectedId;
            } else {
                id = matchingIds == null || matchingIds.isEmpty()
                        ? PgnGameId.create()
                        : matchingIds.removeFirst();
            }
            rebuiltEntries.put(id, scannedEntries.get(index));
            rebuiltFingerprints.put(id, fingerprint);
        }

        List<PgnGameId> affectedIds = determineAffectedIds(rebuiltEntries,
                forcedAffectedId, knownUnchangedIds);
        entries.clear();
        entries.putAll(rebuiltEntries);
        fingerprints.clear();
        fingerprints.putAll(rebuiltFingerprints);
        revision++;
        publish(new PgnDocumentEvent(type, this, revision, affectedIds));
    }

    private int resolveForcedIndex(PgnDocumentEvent.Type type,
                                   PgnGameId forcedAffectedId,
                                   int scannedCount) {
        if (type != PgnDocumentEvent.Type.GAME_REPLACED || forcedAffectedId == null) {
            return -1;
        }
        if (scannedCount < entries.size()) {
            return -1;
        }
        int index = indexOf(forcedAffectedId);
        if (index < 0 || index >= scannedCount) {
            return -1;
        }
        return index;
    }

    // Scan game headers and byte offsets without modifying document state on I/O failure.
    private ArrayList<PgnGameInfo> scanEntries(ProgressListener progressListener)
            throws IOException {
        ArrayList<PgnGameInfo> scannedEntries = new ArrayList<>();
        long fileSize = Files.size(path);
        long gamesRead = 0;

        try (PgnByteLexer lexer = new PgnByteLexer(path.toFile())) {
            int token;
            PgnGameInfo current = null;

            while ((token = lexer.nextToken()) != PgnByteLexer.TOKEN_EOF) {
                if (progressListener != null && progressListener.isCancelled()) {
                    break;
                }

                if (token == PgnByteLexer.TOKEN_TAG) {
                    if (current == null) {
                        current = new PgnGameInfo();
                        current.setOffset(lexer.getTagStartOffset());
                    }
                    applyTag(current, lexer.getTagName(), lexer.getTagValue());
                    continue;
                }

                if (current != null) {
                    gamesRead++;
                    if (gamesRead > PROGRESS_BATCH_SIZE) {
                        reportProgress(progressListener, current.getOffset(), fileSize);
                        gamesRead = 0;
                    }
                    if (current.isValid()) {
                        scannedEntries.add(current);
                    }
                    current = null;
                }

                int nextToken = lexer.skipToNextTag();
                if (nextToken == PgnByteLexer.TOKEN_TAG) {
                    lexer.pushBackToken();
                }
            }

            if (current != null && current.isValid()) {
                scannedEntries.add(current);
            }
        }
        return scannedEntries;
    }

    private void applyTag(PgnGameInfo entry, String tag, String value) {
        switch (tag) {
            case "Event" -> {
                entry.setEvent(value);
                entry.markValid();
            }
            case "Site" -> {
                entry.setSite(value);
                entry.markValid();
            }
            case "Round" -> {
                entry.setRound(value);
                entry.markValid();
            }
            case "White" -> {
                entry.setWhite(value);
                entry.markValid();
            }
            case "Black" -> {
                entry.setBlack(value);
                entry.markValid();
            }
            case "Result" -> {
                entry.setResult(value);
                entry.markValid();
            }
            case "Date" -> {
                entry.setDate(value);
                entry.markValid();
            }
            case "ECO" -> {
                entry.setEco(value);
                entry.markValid();
            }
            case "WhiteElo" -> {
                entry.setWhiteElo(value);
                entry.markValid();
            }
            case "BlackElo" -> {
                entry.setBlackElo(value);
                entry.markValid();
            }
            default -> {
                // Ignore non-indexed PGN tags during header scan.
            }
        }
    }

    private void reportProgress(ProgressListener listener, long offset, long fileSize) {
        if (listener == null || fileSize <= 0) {
            return;
        }
        int percent = (int) ((offset * 100L) / fileSize);
        listener.onProgress(percent);
    }

    private List<PgnGameId> determineAffectedIds(Map<PgnGameId, PgnGameInfo> rebuiltEntries,
                                                  PgnGameId forcedAffectedId,
                                                  List<PgnGameId> knownUnchangedIds) {
        ArrayList<PgnGameId> affectedIds = new ArrayList<>();
        if (forcedAffectedId != null) {
            affectedIds.add(forcedAffectedId);
            return affectedIds;
        }
        if (knownUnchangedIds != null) {
            for (PgnGameId id : rebuiltEntries.keySet()) {
                if (!knownUnchangedIds.contains(id)) {
                    affectedIds.add(id);
                }
            }
            return affectedIds;
        }
        for (PgnGameId id : entries.keySet()) {
            if (!rebuiltEntries.containsKey(id)) {
                affectedIds.add(id);
            }
        }
        for (PgnGameId id : rebuiltEntries.keySet()) {
            if (!entries.containsKey(id)) {
                affectedIds.add(id);
            }
        }
        return affectedIds;
    }

    private String fingerprint(PgnGameInfo entry) {
        try {
            return new PgnPrinter().printGame(loadGame(entry));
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

    private void publish(PgnDocumentEvent event) {
        for (PgnDocumentListener listener : List.copyOf(listeners)) {
            listener.onDocumentChanged(event);
        }
    }
}
