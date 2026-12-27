/* JFXChess - A Chess Graphical User Interface
 * Copyright (C) 2026 Dominik Klein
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

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public interface ChessDatabase {

    void open(String filename) throws IOException;

    void createNew(String filename) throws IOException;

    void close() throws IOException;

    boolean isOpen();

    String getFilename();

    Path getPath();

    void scanGames(ProgressListener listener);

    void scanGames();

    ArrayList<GameInfo> getIndex();

    // Read-only random-access view of active games without copying millions of references.
    default List<GameInfo> getIndexView() {
        return Collections.unmodifiableList(getIndex());
    }

    default int getGameCount() {
        return getIndexView().size();
    }

    default GameInfo getGameAt(int index) {
        return getIndexView().get(index);
    }

    default GameInfo findGameById(UUID id) {
        if (id == null) {
            return null;
        }
        for (GameInfo info : getIndexView()) {
            if (info != null && id.equals(info.getId())) {
                return info;
            }
        }
        return null;
    }

    default int indexOfGameId(UUID id) {
        if (id == null) {
            return -1;
        }
        List<GameInfo> idx = getIndexView();
        for (int i = 0; i < idx.size(); i++) {
            GameInfo info = idx.get(i);
            if (info != null && id.equals(info.getId())) {
                return i;
            }
        }
        return -1;
    }

    ArrayList<GameInfo> getSearchResults();

    // Read-only random-access view of active search hits without copying references.
    default List<GameInfo> getSearchResultsView() {
        return Collections.unmodifiableList(getSearchResults());
    }

    boolean isSearchActive();

    void resetSearch();

    Game loadGame(GameInfo info) throws IOException;

    default Game loadGame(int index) throws IOException {
        int count = getGameCount();
        if (index < 0 || index >= count) {
            throw new IndexOutOfBoundsException("Game index outside database: " + index);
        }
        return loadGame(getGameAt(index));
    }

    // Stream games in order; implementations may reuse file handles across the batch.
    default void forEachGame(List<GameInfo> games,
                             GameVisitor visitor,
                             ProgressListener listener) throws IOException {
        Objects.requireNonNull(games, "games");
        Objects.requireNonNull(visitor, "visitor");
        int total = games.size();
        if (total == 0) {
            if (listener != null) {
                listener.onProgress(100);
            }
            return;
        }
        int lastPct = -1;
        for (int i = 0; i < total; i++) {
            if (listener != null && listener.isCancelled()) {
                return;
            }
            GameInfo info = games.get(i);
            visitor.visit(info, loadGame(info));
            if (listener != null) {
                int pct = (int) (((long) (i + 1) * 100) / total);
                if (pct != lastPct) {
                    lastPct = pct;
                    listener.onProgress(pct);
                }
            }
        }
    }

    // Stream main-line opening plies up to maxPlies (Integer.MAX_VALUE = unlimited).
    // Returns the number of games processed before completion or cancellation.
    default int forEachOpeningMove(List<GameInfo> games,
                                   int maxPlies,
                                   OpeningMoveVisitor visitor,
                                   ProgressListener listener) throws IOException {
        Objects.requireNonNull(games, "games");
        Objects.requireNonNull(visitor, "visitor");
        int[] processed = {0};
        forEachGame(games, (info, game) -> {
            processed[0]++;
            PolyglotExtBuilder.visitGameMoves(info, game, maxPlies, visitor);
        }, listener);
        return processed[0];
    }

    GameInfo appendGame(Game game) throws IOException;

    void importGames(ChessDatabase sourceDatabase, List<GameInfo> gamesToImport, ProgressListener listener) throws IOException;

    void replaceGame(Game newGame, GameInfo currentGameInfo, ProgressListener listener) throws IOException;

    void replaceGame(Game newGame, GameInfo currentGameInfo) throws IOException;

    void deleteGame(GameInfo info, ProgressListener listener) throws IOException;

    void deleteGame(GameInfo info) throws IOException;

    default void deleteGames(List<GameInfo> infos, ProgressListener listener) throws IOException {
        Objects.requireNonNull(infos, "infos");
        int total = infos.size();
        for (int i = 0; i < total; i++) {
            deleteGame(infos.get(i), null);
            if (listener != null) {
                listener.onProgress((int) (((long) (i + 1) * 100) / total));
            }
        }
        if (total == 0 && listener != null) {
            listener.onProgress(100);
        }
    }

    default void deleteGames(List<GameInfo> infos) throws IOException {
        deleteGames(infos, null);
    }

    void search(SearchPattern pattern, ProgressListener listener);

    void search(SearchPattern pattern);

    default boolean supportsLiveView() {
        return false;
    }

    default List<GameInfo> searchSnapshot(SearchPattern pattern, ProgressListener listener) {
        search(pattern, listener);
        return getSearchResults();
    }

    void addListener(ChessDatabaseListener listener);

    void removeListener(ChessDatabaseListener listener);

    default int indexOf(GameInfo info) {
        if (info == null) {
            return -1;
        }
        return indexOfGameId(info.getId());
    }

    long getRevision();

    default boolean isReadOnly() {
        return false;
    }

    // Resolve a player lookup target from a game row without exposing format-specific IDs.
    default PlayerSummary playerFromGame(GameInfo info, PlayerSide side) {
        if (info == null || side == null) {
            return null;
        }
        String name = (side == PlayerSide.WHITE) ? info.getWhite() : info.getBlack();
        if (PlayerDirectoryScanner.isBlankPlayer(name)) {
            return null;
        }
        return PlayerSummary.forTarget(PlayerSummary.NO_PLAYER_ID, name.trim());
    }

    // Build a searchable summary directory of all players in this open database.
    default PlayerDirectory scanPlayers(ProgressListener listener) {
        return PlayerDirectoryScanner.scanByNames(getIndexView(), getRevision(), listener);
    }

    // Return all games where any target player appeared as White or Black.
    default List<GameInfo> findPlayerGames(List<PlayerSummary> targets) {
        return PlayerDirectoryScanner.filterByNames(getIndexView(), targets);
    }

    static ChessDatabase openDatabase(String filename) throws IOException {
        Objects.requireNonNull(filename, "filename");
        String lower = filename.toLowerCase();
        if (lower.endsWith(".pgn")) {
            PgnChessDatabase db = new PgnChessDatabase();
            db.open(filename);
            return db;
        } else if (lower.endsWith(".si5") || lower.endsWith(".sn5") || lower.endsWith(".sg5")) {
            Scid5ChessDatabase db = new Scid5ChessDatabase();
            db.open(filename);
            return db;
        } else {
            throw new IllegalArgumentException("Unsupported database format: " + filename);
        }
    }

    static ChessDatabase createDatabase(String filename) throws IOException {
        Objects.requireNonNull(filename, "filename");
        String lower = filename.toLowerCase();
        ChessDatabase db;
        if (lower.endsWith(".si5") || lower.endsWith(".sn5") || lower.endsWith(".sg5")) {
            db = new Scid5ChessDatabase();
        } else if (lower.endsWith(".pgn")) {
            db = new PgnChessDatabase();
        } else {
            throw new IllegalArgumentException("Unsupported database format: " + filename);
        }
        db.createNew(filename);
        return db;
    }
}
