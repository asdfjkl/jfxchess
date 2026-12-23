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

import org.asdfjkl.jfxchess.lib.Board;
import org.asdfjkl.jfxchess.lib.Game;
import org.asdfjkl.jfxchess.lib.GameNode;
import org.asdfjkl.jfxchess.lib.Move;
import org.asdfjkl.jfxchess.lib.Arrow;
import org.asdfjkl.jfxchess.lib.ColoredField;

import javax.swing.Timer;
import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;
import java.util.HashMap;
import java.util.Objects;
import java.util.UUID;

public class GameSession {

    public static final String PROP_GAME_CHANGED = "gameChanged";
    public static final String PROP_PGN_HEADERS_CHANGED = "pgnHeadersChanged";
    private static final int NO_MATE_MOVES = -1;

    private final UUID id = UUID.randomUUID();
    private final PropertyChangeSupport propertyChangeSupport =
            new PropertyChangeSupport(this);

    private Game game;
    private EngineSession engineSession;
    private Timer pendingBookTimer;
    private boolean dirty;
    private boolean stale;
    private PgnSourceReference pgnSourceReference;
    private int mode = Model_JFXChess.MODE_ENTER_MOVES;
    private boolean flipBoard;
    private boolean humanPlayerColor = true;
    private boolean blockGui;
    private int computerThinkTimeSecs = 3;
    private int gameAnalysisForPlayer = Model_JFXChess.BOTH_PLAYERS;
    private double gameAnalysisThreshold = 0.5;
    private int gameAnalysisThinkTimeSecs = 3;
    private String currentEngineInfo = "";

    private String currentBestPv = "";
    private int currentBestEval = 0;
    private int currentMateInMoves = NO_MATE_MOVES;
    private boolean currentIsMate = false;

    private String childBestPv = "";
    private int childBestEval = 0;
    private int childMateInMoves = NO_MATE_MOVES;
    private boolean childIsMate = false;

    GameSession(Game game) {
        this.game = Objects.requireNonNull(game, "game");
    }

    public UUID getId() {
        return id;
    }

    public synchronized EngineSession getEngineSession() {
        if (engineSession == null) {
            engineSession = new EngineSession();
            if (activeEngine != null) {
                engineSession.setActiveEngine(activeEngine);
            }
        }
        return engineSession;
    }

    public Game getGame() {
        return game;
    }

    public Board getCurrentBoard() {
        if (game == null || game.getCurrentNode() == null) {
            return null;
        }
        return game.getCurrentNode().getBoard();
    }

    public void setGame(Game game) {
        cancelPendingBookMove();
        Game oldGame = this.game;
        this.game = Objects.requireNonNull(game, "game");
        boolean wasDirty = dirty;
        boolean wasStale = stale;
        dirty = false;
        stale = false;
        previousPlayMode = Model_JFXChess.MODE_ENTER_MOVES;
        propertyChangeSupport.firePropertyChange(PROP_GAME_CHANGED, oldGame, game);
        propertyChangeSupport.firePropertyChange("dirtyChanged", wasDirty, false);
        if (wasStale) {
            propertyChangeSupport.firePropertyChange("staleChanged", true, false);
        }
    }

    // Update PGN headers on the session's game, mark dirty, and notify listeners.
    public void setPgnHeaders(HashMap<String, String> pgnHeaders) {
        Objects.requireNonNull(pgnHeaders, "pgnHeaders");
        game.setPgnHeaders(pgnHeaders);
        markDirty();
        propertyChangeSupport.firePropertyChange(PROP_PGN_HEADERS_CHANGED, null, null);
    }

    public boolean applyMove(Move move) {
        cancelPendingBookMove();
        boolean treeChanged = game.applyMove(move);
        if (treeChanged) {
            markDirty();
            propertyChangeSupport.firePropertyChange("treeChanged", null, null);
        }
        propertyChangeSupport.firePropertyChange("currentGameNodeChanged", null, null);
        return treeChanged;
    }

    public void goToChild(int index) {
        cancelPendingBookMove();
        game.goToChild(index);
        propertyChangeSupport.firePropertyChange("currentGameNodeChanged", null, null);
    }

    public void goToParent() {
        cancelPendingBookMove();
        game.goToParent();
        propertyChangeSupport.firePropertyChange("currentGameNodeChanged", null, null);
    }

    public void goToNode(int nodeId) {
        cancelPendingBookMove();
        GameNode node = game.findNodeById(nodeId);
        game.setCurrent(node);
        propertyChangeSupport.firePropertyChange("currentGameNodeChanged", null, null);
    }

    public void seekToEnd() {
        cancelPendingBookMove();
        game.goToLeaf();
        propertyChangeSupport.firePropertyChange("currentGameNodeChanged", null, null);
    }

    public void seekToBeginning() {
        cancelPendingBookMove();
        game.goToRoot();
        propertyChangeSupport.firePropertyChange("currentGameNodeChanged", null, null);
    }

    public void addOrRemoveArrow(Arrow arrow) {
        game.getCurrentNode().addOrRemoveArrow(arrow);
        markDirty();
        propertyChangeSupport.firePropertyChange("treeChanged", null, null);
    }

    public void addOrRemoveColoredField(ColoredField coloredField) {
        game.getCurrentNode().addOrRemoveColoredField(coloredField);
        markDirty();
        propertyChangeSupport.firePropertyChange("treeChanged", null, null);
    }

    public boolean isDirty() {
        return dirty;
    }

    public boolean isStale() {
        return stale;
    }

    public void markStale() {
        if (!stale) {
            stale = true;
            propertyChangeSupport.firePropertyChange("staleChanged", false, true);
        }
    }

    public void markDirty() {
        if (!dirty) {
            dirty = true;
            propertyChangeSupport.firePropertyChange("dirtyChanged", false, true);
        }
    }

    public void markClean() {
        boolean wasDirty = dirty;
        boolean wasStale = stale;
        dirty = false;
        stale = false;
        if (wasDirty) {
            propertyChangeSupport.firePropertyChange("dirtyChanged", true, false);
        }
        if (wasStale) {
            propertyChangeSupport.firePropertyChange("staleChanged", true, false);
        }
    }

    public PgnSourceReference getPgnSourceReference() {
        return pgnSourceReference;
    }

    public void setPgnSourceReference(PgnSourceReference pgnSourceReference) {
        PgnSourceReference oldReference = this.pgnSourceReference;
        this.pgnSourceReference = pgnSourceReference;
        propertyChangeSupport.firePropertyChange(
                "pgnSourceChanged",
                oldReference,
                pgnSourceReference
        );
    }

    public void addPropertyChangeListener(PropertyChangeListener listener) {
        propertyChangeSupport.addPropertyChangeListener(listener);
    }

    public void removePropertyChangeListener(PropertyChangeListener listener) {
        propertyChangeSupport.removePropertyChangeListener(listener);
    }

    // Replace any pending delayed book move with a single-shot Swing Timer on the EDT.
    synchronized void scheduleBookMove(int delayMs, Runnable action) {
        Objects.requireNonNull(action, "action");
        cancelPendingBookMove();
        int safeDelay = Math.max(0, delayMs);
        Timer[] holder = new Timer[1];
        Timer timer = new Timer(safeDelay, evt -> {
            synchronized (GameSession.this) {
                if (pendingBookTimer != holder[0]) {
                    return;
                }
                pendingBookTimer = null;
            }
            action.run();
        });
        timer.setRepeats(false);
        holder[0] = timer;
        pendingBookTimer = timer;
        timer.start();
    }

    // Stop and clear any delayed book move timer pending for this session.
    synchronized void cancelPendingBookMove() {
        if (pendingBookTimer != null) {
            pendingBookTimer.stop();
            pendingBookTimer = null;
        }
    }

    public void close() {
        mode = Model_JFXChess.MODE_ENTER_MOVES;
        cancelPendingBookMove();
        EngineSession toStop;
        synchronized (this) {
            toStop = engineSession;
        }
        if (toStop != null) {
            toStop.stop();
        }
    }

    public int getMode() {
        return mode;
    }

    public void setMode(int mode) {
        cancelPendingBookMove();
        int oldMode = this.mode;
        this.mode = mode;
        propertyChangeSupport.firePropertyChange("modeChanged", oldMode, mode);
    }

    public boolean getFlipBoard() {
        return flipBoard;
    }

    public void setFlipBoard(boolean flipBoard) {
        boolean oldFlipBoard = this.flipBoard;
        this.flipBoard = flipBoard;
        propertyChangeSupport.firePropertyChange("boardFlipped", oldFlipBoard, flipBoard);
    }

    public boolean getHumanPlayerColor() {
        return humanPlayerColor;
    }

    public void setHumanPlayerColor(boolean humanPlayerColor) {
        this.humanPlayerColor = humanPlayerColor;
    }

    public boolean isBlockGui() {
        return blockGui;
    }

    public void setBlockGui(boolean blockGui) {
        boolean oldBlockGui = this.blockGui;
        this.blockGui = blockGui;
        propertyChangeSupport.firePropertyChange("blockGUI", oldBlockGui, blockGui);
    }

    public int getComputerThinkTimeSecs() {
        return computerThinkTimeSecs;
    }

    public void setComputerThinkTimeSecs(int computerThinkTimeSecs) {
        this.computerThinkTimeSecs = computerThinkTimeSecs;
    }

    public int getGameAnalysisForPlayer() {
        return gameAnalysisForPlayer;
    }

    public void setGameAnalysisForPlayer(int gameAnalysisForPlayer) {
        this.gameAnalysisForPlayer = gameAnalysisForPlayer;
    }

    public double getGameAnalysisThreshold() {
        return gameAnalysisThreshold;
    }

    public void setGameAnalysisThreshold(double gameAnalysisThreshold) {
        this.gameAnalysisThreshold = gameAnalysisThreshold;
    }

    public int getGameAnalysisThinkTimeSecs() {
        return gameAnalysisThinkTimeSecs;
    }

    public void setGameAnalysisThinkTimeSecs(int gameAnalysisThinkTimeSecs) {
        this.gameAnalysisThinkTimeSecs = gameAnalysisThinkTimeSecs;
    }

    // Reset per-session full-game analysis scratch state before a new analysis run.
    void resetAnalysisState() {
        currentBestPv = "";
        currentBestEval = 0;
        currentMateInMoves = NO_MATE_MOVES;
        currentIsMate = false;
        childBestPv = "";
        childBestEval = 0;
        childMateInMoves = NO_MATE_MOVES;
        childIsMate = false;
    }

    // Shift current-node evaluation into child-node slots when stepping back one ply.
    void shiftAnalysisToChild() {
        childBestPv = currentBestPv;
        childBestEval = currentBestEval;
        childMateInMoves = currentMateInMoves;
        childIsMate = currentIsMate;
    }

    String getCurrentBestPv() {
        return currentBestPv;
    }

    void setCurrentBestPv(String currentBestPv) {
        this.currentBestPv = (currentBestPv != null) ? currentBestPv : "";
    }

    int getCurrentBestEval() {
        return currentBestEval;
    }

    void setCurrentBestEval(int currentBestEval) {
        this.currentBestEval = currentBestEval;
    }

    int getCurrentMateInMoves() {
        return currentMateInMoves;
    }

    boolean isCurrentMate() {
        return currentIsMate;
    }

    void setCurrentMate(int mateInMoves) {
        this.currentIsMate = true;
        this.currentMateInMoves = mateInMoves;
    }

    void clearCurrentMate() {
        this.currentIsMate = false;
        this.currentMateInMoves = NO_MATE_MOVES;
    }

    String getChildBestPv() {
        return childBestPv;
    }

    void setChildBestPv(String childBestPv) {
        this.childBestPv = (childBestPv != null) ? childBestPv : "";
    }

    int getChildBestEval() {
        return childBestEval;
    }

    void setChildBestEval(int childBestEval) {
        this.childBestEval = childBestEval;
    }

    int getChildMateInMoves() {
        return childMateInMoves;
    }

    boolean isChildMate() {
        return childIsMate;
    }

    void setChildMate(int mateInMoves) {
        this.childIsMate = true;
        this.childMateInMoves = mateInMoves;
    }

    void clearChildMate() {
        this.childIsMate = false;
        this.childMateInMoves = NO_MATE_MOVES;
    }

    public String getCurrentEngineInfo() {
        return currentEngineInfo;
    }

    public void setCurrentEngineInfo(String currentEngineInfo) {
        String oldEngineInfo = this.currentEngineInfo;
        this.currentEngineInfo = currentEngineInfo;
        propertyChangeSupport.firePropertyChange("engineInfo", oldEngineInfo, currentEngineInfo);
    }

    private Engine activeEngine;
    private int previousPlayMode = Model_JFXChess.MODE_ENTER_MOVES;

    public Engine getActiveEngine() {
        if (activeEngine != null) {
            return activeEngine;
        } else if (engineSession != null) {
            return engineSession.getActiveEngine();
        } else {
            return null;
        }
    }

    public void setActiveEngine(Engine activeEngine) {
        Engine oldEngine = this.activeEngine;
        this.activeEngine = activeEngine;
        // Sync to an existing EngineSession without spawning one for idle tabs.
        synchronized (this) {
            if (engineSession != null) {
                engineSession.setActiveEngine(activeEngine);
            }
        }
        propertyChangeSupport.firePropertyChange("activeEngineChanged", oldEngine, activeEngine);
    }

    public int getPreviousPlayMode() {
        return previousPlayMode;
    }

    public void setPreviousPlayMode(int previousPlayMode) {
        this.previousPlayMode = previousPlayMode;
    }
}
