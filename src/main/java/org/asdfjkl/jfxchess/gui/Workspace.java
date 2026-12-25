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

import org.asdfjkl.jfxchess.lib.ChessDatabase;
import org.asdfjkl.jfxchess.lib.ChessDatabaseEvent;
import org.asdfjkl.jfxchess.lib.Game;
import org.asdfjkl.jfxchess.lib.GameInfo;
import org.asdfjkl.jfxchess.lib.PgnPrinter;
import org.asdfjkl.jfxchess.lib.PgnReader;

import javax.swing.SwingUtilities;
import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public class Workspace {

    public static final String PROP_DATABASE_CHANGED = "databaseChanged";
    public static final String PROP_SESSIONS_REORDERED = "sessionsReordered";

    private final PropertyChangeSupport propertyChangeSupport =
            new PropertyChangeSupport(this);
    private final ArrayList<GameSession> sessions = new ArrayList<>();
    private final Map<Path, ChessDatabase> databases = new HashMap<>();
    private final Map<Path, PgnDocument> documents = new HashMap<>();

    private GameSession activeSession;

    public GameSession createSession(Game game) {
        GameSession session = new GameSession(copyGame(game));
        sessions.add(session);
        propertyChangeSupport.firePropertyChange("sessionAdded", null, session);
        setActiveSession(session);
        return session;
    }

    public void closeSession(GameSession session) {
        Objects.requireNonNull(session, "session");
        if (!sessions.remove(session)) {
            throw new IllegalArgumentException("session is not in this workspace");
        }
        session.close();
        propertyChangeSupport.firePropertyChange("sessionRemoved", session, null);
        if (session == activeSession) {
            GameSession replacement = sessions.isEmpty()
                    ? null
                    : sessions.get(sessions.size() - 1);
            setActiveSession(replacement);
        }
    }

    // Reorder a session within the workspace without changing the active session.
    public boolean moveSession(GameSession session, TabMoveTarget target) {
        Objects.requireNonNull(session, "session");
        Objects.requireNonNull(target, "target");

        int index = sessions.indexOf(session);
        if (index < 0) {
            throw new IllegalArgumentException("session is not in this workspace");
        }

        int targetIndex = resolveTargetIndex(index, target);
        if (targetIndex < 0 || targetIndex >= sessions.size() || targetIndex == index) {
            return false;
        }

        sessions.remove(index);
        sessions.add(targetIndex, session);
        propertyChangeSupport.firePropertyChange(PROP_SESSIONS_REORDERED, null, session);
        return true;
    }

    // Close all sessions strictly to the left or right of anchor, keeping anchor open.
    public void closeSessions(GameSession anchor, TabCloseSide side) {
        Objects.requireNonNull(anchor, "anchor");
        Objects.requireNonNull(side, "side");

        int index = sessions.indexOf(anchor);
        if (index < 0) {
            throw new IllegalArgumentException("session is not in this workspace");
        }

        int fromIndex = (side == TabCloseSide.LEFT) ? 0 : index + 1;
        int toIndex = (side == TabCloseSide.LEFT) ? index : sessions.size();
        if (fromIndex >= toIndex) {
            return;
        }

        List<GameSession> toClose = new ArrayList<>(sessions.subList(fromIndex, toIndex));
        if (activeSession != null && toClose.contains(activeSession)) {
            // Switch once to anchor so closing multiple tabs avoids intermediate activations.
            setActiveSession(anchor);
        }

        for (GameSession session : toClose) {
            closeSession(session);
        }
    }

    // Stop every session's engine cleanly on application exit.
    public void closeAllSessions() {
        for (GameSession session : new ArrayList<>(sessions)) {
            try {
                session.close();
            } catch (Throwable ex) {
                System.err.println("[ERROR] Failed to close session engine: " + ex);
            }
        }
    }

    private int resolveTargetIndex(int index, TabMoveTarget target) {
        return switch (target) {
            case LEFT -> index - 1;
            case RIGHT -> index + 1;
            case START -> 0;
            case END -> sessions.size() - 1;
        };
    }

    public List<GameSession> getSessions() {
        return Collections.unmodifiableList(sessions);
    }

    public GameSession getActiveSession() {
        return activeSession;
    }

    public void setActiveSession(GameSession session) {
        if (session != null && !sessions.contains(session)) {
            throw new IllegalArgumentException("session is not in this workspace");
        }
        GameSession oldSession = activeSession;
        activeSession = session;
        propertyChangeSupport.firePropertyChange(
                "activeSessionChanged",
                oldSession,
                activeSession
        );
    }

    public GameSession getSession(UUID sessionId) {
        for (GameSession session : sessions) {
            if (session.getId().equals(sessionId)) {
                return session;
            }
        }
        return null;
    }

    public ChessDatabase getOrCreateDatabase(Path path) {
        Path canonicalPath = normalizeDatabasePath(path);
        ChessDatabase database = databases.get(canonicalPath);
        if (database != null && !database.isOpen()) {
            // Evict closed cached instance so reopening creates a live handle.
            databases.remove(canonicalPath);
            database = null;
        }
        if (database == null) {
            try {
                if (Files.exists(canonicalPath)) {
                    database = ChessDatabase.openDatabase(canonicalPath.toString());
                } else if (isCompanionDatabasePath(path)) {
                    throw new IOException("Database header file not found: " + canonicalPath.getFileName());
                } else {
                    database = ChessDatabase.createDatabase(canonicalPath.toString());
                }
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
            database.addListener(this::onDatabaseChanged);
            databases.put(canonicalPath, database);
        }
        return database;
    }

    public void closeAndRemoveDatabase(Path path) {
        if (path == null) {
            return;
        }
        Path canonicalPath = normalizeDatabasePath(path);
        ChessDatabase existing = databases.remove(canonicalPath);
        if (existing != null) {
            try {
                existing.close();
            } catch (IOException ignored) {
            }
        }
    }

    private static boolean isCompanionDatabasePath(Path path) {
        String lower = path.toString().toLowerCase(Locale.ROOT);
        return lower.endsWith(".sn5") || lower.endsWith(".sg5")
                || lower.endsWith(".cbg") || lower.endsWith(".cba")
                || lower.endsWith(".cbp") || lower.endsWith(".cbt")
                || lower.endsWith(".cbc") || lower.endsWith(".cbs")
                || lower.endsWith(".2cbg") || lower.endsWith(".2cba")
                || lower.endsWith(".2lid");
    }

    private static Path normalizeDatabasePath(Path path) {
        Path canonicalPath = Objects.requireNonNull(path, "path")
                .toAbsolutePath()
                .normalize();
        String filename = canonicalPath.toString();
        String lower = filename.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".sn5") || lower.endsWith(".sg5")) {
            return resolveHeaderSibling(canonicalPath, 4, ".si5");
        } else if (lower.endsWith(".cbg") || lower.endsWith(".cba")
                || lower.endsWith(".cbp") || lower.endsWith(".cbt")
                || lower.endsWith(".cbc") || lower.endsWith(".cbs")) {
            return resolveHeaderSibling(canonicalPath, 4, ".cbh");
        } else if (lower.endsWith(".2cbg") || lower.endsWith(".2cba") || lower.endsWith(".2lid")) {
            return resolveHeaderSibling(canonicalPath, 5, ".2cbh");
        }
        return canonicalPath;
    }

    // Match existing primary header case-insensitively (e.g. FOO.SI5) before defaulting to lowercase.
    private static Path resolveHeaderSibling(Path companionPath, int extLen, String primaryExt) {
        String full = companionPath.toString();
        Path lowerTarget = Path.of(full.substring(0, full.length() - extLen) + primaryExt);
        if (Files.exists(lowerTarget)) {
            return lowerTarget;
        }
        Path upperTarget = Path.of(full.substring(0, full.length() - extLen)
                + primaryExt.toUpperCase(Locale.ROOT));
        if (Files.exists(upperTarget)) {
            return upperTarget;
        }
        Path parent = lowerTarget.getParent();
        Path targetFileName = lowerTarget.getFileName();
        if (parent == null || targetFileName == null || !Files.isDirectory(parent)) {
            return lowerTarget;
        }
        String wanted = targetFileName.toString();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(parent)) {
            for (Path entry : stream) {
                Path entryName = entry.getFileName();
                if (entryName != null && entryName.toString().equalsIgnoreCase(wanted)) {
                    return entry.toAbsolutePath().normalize();
                }
            }
        } catch (IOException ignored) {
        }
        return lowerTarget;
    }

    public List<ChessDatabase> getDatabases() {
        return List.copyOf(databases.values());
    }

    public PgnDocument getOrCreateDocument(Path path) {
        Path canonicalPath = Objects.requireNonNull(path, "path")
                .toAbsolutePath()
                .normalize();
        getOrCreateDatabase(canonicalPath);
        PgnDocument document = documents.get(canonicalPath);
        if (document == null) {
            document = new PgnDocument(canonicalPath, new PgnReader());
            document.addListener(this::onDocumentChanged);
            documents.put(canonicalPath, document);
        }
        return document;
    }

    public List<PgnDocument> getDocuments() {
        return List.copyOf(documents.values());
    }

    public void addPropertyChangeListener(PropertyChangeListener listener) {
        propertyChangeSupport.addPropertyChangeListener(listener);
    }

    public void removePropertyChangeListener(PropertyChangeListener listener) {
        propertyChangeSupport.removePropertyChangeListener(listener);
    }

    private Game copyGame(Game game) {
        Objects.requireNonNull(game, "game");
        PgnPrinter printer = new PgnPrinter();
        PgnReader reader = new PgnReader();
        return reader.readGame(printer.printGame(game));
    }

    public void onDatabaseChanged(ChessDatabaseEvent event) {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(() -> onDatabaseChanged(event));
            return;
        }
        for (GameSession session : sessions) {
            PgnSourceReference source = session.getPgnSourceReference();
            if (source == null ||
                    !source.getDocumentPath().equals(event.getDatabase().getPath())) {
                continue;
            }

            boolean isAffected = false;
            for (GameInfo affected : event.getAffectedGames()) {
                if (affected.getId().equals(source.getGameId().getValue())) {
                    isAffected = true;
                    break;
                }
            }

            if (!isAffected && event.getType() != ChessDatabaseEvent.Type.INDEX_REBUILT) {
                continue;
            }

            if (event.getType() == ChessDatabaseEvent.Type.GAME_DELETED) {
                session.markStale();
                continue;
            }

            if (session.isDirty()) {
                session.markStale();
                continue;
            }

            try {
                GameInfo currentInfo = null;
                for (GameInfo info : event.getDatabase().getIndex()) {
                    if (info.getId().equals(source.getGameId().getValue())) {
                        currentInfo = info;
                        break;
                    }
                }
                if (currentInfo == null) {
                    session.markStale();
                    continue;
                }
                session.setGame(event.getDatabase().loadGame(currentInfo));
                session.setPgnSourceReference(new PgnSourceReference(
                        event.getDatabase().getPath(),
                        source.getGameId(),
                        event.getRevision()
                ));
            } catch (IOException | IllegalArgumentException exception) {
                session.markStale();
            }
        }

        // Notify UI views (e.g., View_Database) on EDT after session sync finishes.
        propertyChangeSupport.firePropertyChange(PROP_DATABASE_CHANGED, null, event);
    }

    private void onDocumentChanged(PgnDocumentEvent event) {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(() -> onDocumentChanged(event));
            return;
        }
        for (GameSession session : sessions) {
            PgnSourceReference source = session.getPgnSourceReference();
            if (source == null ||
                    !source.getDocumentPath().equals(event.getDocument().getPath()) ||
                    !event.getAffectedGameIds().contains(source.getGameId())) {
                continue;
            }
            if (session.isDirty()) {
                session.markStale();
                continue;
            }
            try {
                session.setGame(event.getDocument().loadGame(source.getGameId()));
                session.setPgnSourceReference(new PgnSourceReference(
                        event.getDocument().getPath(),
                        source.getGameId(),
                        event.getRevision()
                ));
            } catch (IOException | IllegalArgumentException exception) {
                session.markStale();
            }
        }
    }
}
