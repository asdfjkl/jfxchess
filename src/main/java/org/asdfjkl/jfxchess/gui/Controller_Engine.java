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

import org.asdfjkl.jfxchess.lib.*;

import javax.swing.*;
import java.awt.event.ActionListener;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.io.File;
import java.text.DecimalFormat;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

public class Controller_Engine implements PropertyChangeListener {

    private static final String PROP_SESSION_ADDED = "sessionAdded";
    private static final String PROP_SESSION_REMOVED = "sessionRemoved";
    private static final String PROP_ENGINE_INFO_FROM_THREAD = "engineInfoFromThread";
    private static final String PROP_GAME_CHANGED = "gameChanged";
    private static final String PREFIX_INFO = "INFO";
    private static final String PREFIX_BESTMOVE_PIPE = "BESTMOVE|";
    private static final String CMD_STOP = "stop";
    private static final String CMD_ISREADY = "isready";
    private static final String UCI_NO_MOVE = "(none)";
    private static final String UCI_NULL_MOVE = "0000";
    private static final int MIN_BESTMOVE_FIELDS = 2;
    private static final int FULL_BESTMOVE_FIELDS = 7;
    private static final int MS_PER_SECOND = 1000;
    private static final int GAME_ANALYSIS_MULTIPV = 1;
    private static final int CHECKMATE_MOVES = 0;
    private static final double CENTIPAWNS_PER_PAWN = 100.0;
    // Book depth by strength: Elo <= tier[i] -> book stops after plies[i]
    private static final int[] BOOK_ELO_TIERS = {1400, 1600, 1800, 2000, 2200};
    private static final int[] BOOK_MAX_PLIES = {10, 12, 14, 16, 18};
    private static final String MSG_NO_MOVES_TO_ANALYZE = I18n.tr("engine.no.moves");
    private static final String MSG_GAME_ANALYSIS_FINISHED = I18n.tr("engine.analysis.finished");
    private static final String COMMENT_LAST_BOOK_MOVE = "last book move";
    private static final String FLAG_TRUE = "true";
    private static final String MATE_WHITE_PREFIX = "#";
    private static final String MATE_BLACK_PREFIX = "#-";
    private static final String EVAL_DECIMAL_PATTERN = "0.00";
    private static final int ENGINE_START_POLL_MS = 10;
    private static final int ENGINE_START_TIMEOUT_MS = 1500;
    private static final String HEADER_RESULT = "Result";
    private static final String RESULT_WHITE_WINS = "1-0";
    private static final String RESULT_BLACK_WINS = "0-1";
    private static final String RESULT_DRAW = "1/2-1/2";
    private static final String MSG_CHECKMATE = I18n.tr("engine.checkmate");
    private static final String MSG_STALEMATE = I18n.tr("engine.stalemate");
    private static final String MSG_DRAW_THREEFOLD = I18n.tr("engine.draw.threefold");
    private static final String MSG_DRAW_INSUFFICIENT = I18n.tr("engine.draw.insufficient");
    private static final String MSG_ENGINE_START_FAILED = I18n.tr("engine.start.failed");
    private static final String TITLE_ENGINE_ERROR = I18n.tr("engine.error.title");

    enum StartResult {
        STARTED,
        MISSING_BINARY
    }

    private enum HumanSide {
        WHITE,
        BLACK
    }

    private enum GuiLock {
        LOCK,
        UNLOCK
    }

    private enum MateWinner {
        WHITE,
        BLACK
    }

    private final Model_JFXChess model;
    private final Set<EngineSession> registeredEngineSessions = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<GameSession, EngineSession> trackedSessionEngines = new IdentityHashMap<>();
    private final Map<GameSession, Game> trackedSessionGames = new IdentityHashMap<>();
    private final Map<EngineSession, PropertyChangeListener> engineSessionListeners = new IdentityHashMap<>();
    private Workspace observedWorkspace;
    private final PropertyChangeListener workspaceListener = this::onWorkspaceChanged;
    private final String playInfo =
            "INFO <table border=\"0\" cellspacing=\"0\" cellpadding=\"4\" width=\"100%\">" +
                    "  <tr>" +
                    "    <td>" +
                    "      <table border=\"0\" cellspacing=\"0\" cellpadding=\"0\" width=\"50%\">" +
                    "        <tr>" +
                    "          <td>ENGINE_ID</td>" +
                    "          <td></td>" +
                    "          <td></td>" +
                    "          <td></td>" +
                    "          <td></td>" +
                    "        </tr>" +
                    "      </table>" +
                    "    </td>" +
                    "  </tr>" +
                    "  <tr>" +
                    "    <td>&nbsp;</td>" +
                    "  </tr>" +
                    "  <tr>" +
                    "    <td>" +
                    "      MESSAGE" +
                    "    </td>" +
                    "  </tr>" +
                    "</table>";

    public Controller_Engine(Model_JFXChess model) {
        this.model = model;
        model.addListener(this);
        initWorkspaceListeners();
        listenToActiveEngineSession();
    }

    private boolean isEngineActiveMode(GameSession session) {
        return session != null && session.getMode() != Model_JFXChess.MODE_ENTER_MOVES;
    }

    private void ensureSessionEngineListener(GameSession session) {
        if (session == null) {
            return;
        }
        initWorkspaceListeners();
        EngineSession engineSession = session.getEngineSession();
        if (engineSession == null || registeredEngineSessions.contains(engineSession)) {
            return;
        }
        PropertyChangeListener listener = createEngineListener(session, engineSession);
        registeredEngineSessions.add(engineSession);
        trackedSessionEngines.put(session, engineSession);
        engineSessionListeners.put(engineSession, listener);
        engineSession.addPropertyChangeListener(listener);
    }

    // Marshal off-EDT engine events onto the Swing EDT; coalesce INFO, never drop BESTMOVE.
    private PropertyChangeListener createEngineListener(GameSession session, EngineSession engineSession) {
        AtomicReference<String> pendingInfo = new AtomicReference<>();
        AtomicBoolean infoScheduled = new AtomicBoolean(false);
        Runnable drainInfo = () -> {
            infoScheduled.set(false);
            String latest = pendingInfo.getAndSet(null);
            if (latest == null || engineSession.isShutdownRequested()) {
                return;
            }
            handleNewEngineInfo(session, latest);
        };

        return evt -> {
            if (!PROP_ENGINE_INFO_FROM_THREAD.equals(evt.getPropertyName())) {
                return;
            }
            Object newValue = evt.getNewValue();
            if (!(newValue instanceof String payload)) {
                return;
            }
            if (SwingUtilities.isEventDispatchThread()) {
                handleNewEngineInfo(session, payload);
                return;
            }
            if (payload.startsWith(PREFIX_INFO)) {
                pendingInfo.set(payload);
                if (infoScheduled.compareAndSet(false, true)) {
                    SwingUtilities.invokeLater(drainInfo);
                }
                return;
            }
            SwingUtilities.invokeLater(() -> {
                if (!engineSession.isShutdownRequested()) {
                    handleNewEngineInfo(session, payload);
                }
            });
        };
    }

    private void detachSessionEngineListener(GameSession session) {
        if (session == null) {
            return;
        }
        EngineSession engineSession = trackedSessionEngines.remove(session);
        if (engineSession == null) {
            return;
        }
        registeredEngineSessions.remove(engineSession);
        PropertyChangeListener listener = engineSessionListeners.remove(engineSession);
        if (listener != null) {
            engineSession.removePropertyChangeListener(listener);
        }
    }

    private void initWorkspaceListeners() {
        Workspace ws = model.getWorkspace();
        if (ws == null || ws == observedWorkspace) {
            return;
        }
        if (observedWorkspace != null) {
            observedWorkspace.removePropertyChangeListener(workspaceListener);
        }
        observedWorkspace = ws;
        // Skip idle MODE_ENTER_MOVES tabs; attach listeners lazily when an engine starts.
        for (GameSession s : ws.getSessions()) {
            trackedSessionGames.putIfAbsent(s, s.getGame());
            if (isEngineActiveMode(s)) {
                ensureSessionEngineListener(s);
            }
        }
        ws.addPropertyChangeListener(workspaceListener);
    }

    private void onWorkspaceChanged(PropertyChangeEvent evt) {
        if (PROP_SESSION_ADDED.equals(evt.getPropertyName())) {
            GameSession added = (GameSession) evt.getNewValue();
            if (added != null) {
                trackedSessionGames.putIfAbsent(added, added.getGame());
            }
            if (isEngineActiveMode(added)) {
                ensureSessionEngineListener(added);
            }
            return;
        }
        if (PROP_SESSION_REMOVED.equals(evt.getPropertyName())) {
            GameSession removed = (GameSession) evt.getOldValue();
            trackedSessionGames.remove(removed);
            detachSessionEngineListener(removed);
        }
    }

    private EngineSession getEngineSession() {
        return model.getGameSession().getEngineSession();
    }

    private void listenToActiveEngineSession() {
        initWorkspaceListeners();
        GameSession active = model.getGameSession();
        if (active != null) {
            trackedSessionGames.putIfAbsent(active, active.getGame());
        }
        if (isEngineActiveMode(active)) {
            ensureSessionEngineListener(active);
        }
    }

    public void sendCommand(GameSession session, String cmd) {
        if (session == null) {
            return;
        }
        ensureSessionEngineListener(session);
        try {
            session.getEngineSession().sendCommand(cmd);
        } catch (InterruptedException e) {
            e.printStackTrace();
        }
    }

    public void sendCommand(String cmd) {
        sendCommand(model.getGameSession(), cmd);
    }

    public void stopEngine(GameSession session) {
        if (session == null) {
            return;
        }
        session.cancelPendingBookMove();
        // Avoid spawning an EngineSession just to stop an already idle tab.
        if (!trackedSessionEngines.containsKey(session)
                && session.getMode() == Model_JFXChess.MODE_ENTER_MOVES) {
            return;
        }
        sendCommand(session, "stop");
        sendCommand(session, "quit");
    }

    public void stopEngine() {
        stopEngine(model.getGameSession());
    }

    public StartResult restartEngine(GameSession session, Engine activeEngine) {
        if (session == null || activeEngine == null) {
            return StartResult.MISSING_BINARY;
        }
        session.setActiveEngine(activeEngine);
        ensureSessionEngineListener(session);
        stopEngine(session);

        // Fail fast if engine binary path is blank or missing on disk (avoids 1.5s UI stall).
        String enginePath = activeEngine.getPath();
        if (enginePath == null || enginePath.isBlank()) {
            return StartResult.MISSING_BINARY;
        }
        File engineFile = new File(enginePath);
        if (engineFile.isAbsolute() && !engineFile.isFile()) {
            return StartResult.MISSING_BINARY;
        }

        EngineSession engineSession = session.getEngineSession();
        long prevStartAttempts = engineSession.getStartAttemptCount();
        sendCommand(session, "start " + enginePath);
        int countMs = 0;
        do {
            try {
                Thread.sleep(ENGINE_START_POLL_MS);
                countMs += ENGINE_START_POLL_MS;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        } while (engineSession.getStartAttemptCount() == prevStartAttempts
                && countMs < ENGINE_START_TIMEOUT_MS);

        if (engineSession.getStartAttemptCount() == prevStartAttempts
                || !engineSession.isEngineRunning()) {
            return StartResult.MISSING_BINARY;
        }

        sendCommand(session, "uci");
        for (EngineOption enOpt : activeEngine.options) {
            if (enOpt.isNotDefault()) {
                sendCommand(session, enOpt.toUciCommand());
            }
        }
        sendCommand(session, "isready");
        sendCommand(session, "ucinewgame");
        sendCommand(session, "isready");
        return StartResult.STARTED;
    }

    public StartResult restartEngine(Engine activeEngine) {
        return restartEngine(model.getGameSession(), activeEngine);
    }

    public void setMultiPV(GameSession session, int n) {
        if (session == null) {
            return;
        }
        Engine currentEngine = session.getActiveEngine();
        if (currentEngine != null && currentEngine.supportsMultiPV()) {
            sendCommand(session, "setoption name MultiPV value " + n);
        }
        session.getEngineSession().setPvLines(n);
    }

    public void setMultiPV(int n) {
        setMultiPV(model.getGameSession(), n);
    }

    public ActionListener incMultiPV() {
        return incMultiPV(model.getGameSession());
    }

    public ActionListener incMultiPV(GameSession session) {
        return e -> {
            if (session == null || session.getMode() != Model_JFXChess.MODE_ANALYSIS) {
                return;
            }

            Engine activeEngine = session.getActiveEngine();
            if (activeEngine == null || !activeEngine.supportsMultiPV()) {
                return;
            }

            int currentMultiPv = activeEngine.getMultiPV();
            int maxPv = Math.min(activeEngine.getMaxMultiPV(), Model_JFXChess.MAX_PV);
            if (currentMultiPv < maxPv) {
                currentMultiPv++;
                activeEngine.setMultiPV(currentMultiPv);
                if (session == model.getGameSession()
                        && model.activeEngine != null
                        && model.activeEngine.equals(activeEngine)) {
                    model.setMultiPv(currentMultiPv);
                }
                syncCatalogMultiPv(activeEngine, currentMultiPv);
                sendCommand(session, "stop");
                sendCommand(session, "isready");
                sendCommand(session, "setoption name MultiPV value " + currentMultiPv);
                sendCommand(session, "isready");
                sendCommand(session, "go infinite");
            }
        };
    }

    public ActionListener decMultiPV() {
        return decMultiPV(model.getGameSession());
    }

    public ActionListener decMultiPV(GameSession session) {
        return e -> {
            if (session == null || session.getMode() != Model_JFXChess.MODE_ANALYSIS) {
                return;
            }

            Engine activeEngine = session.getActiveEngine();
            if (activeEngine == null || !activeEngine.supportsMultiPV()) {
                return;
            }

            int currentMultiPv = activeEngine.getMultiPV();
            if (currentMultiPv > 1) {
                currentMultiPv--;
                activeEngine.setMultiPV(currentMultiPv);
                if (session == model.getGameSession()
                        && model.activeEngine != null
                        && model.activeEngine.equals(activeEngine)) {
                    model.setMultiPv(currentMultiPv);
                }
                syncCatalogMultiPv(activeEngine, currentMultiPv);
                sendCommand(session, "stop");
                sendCommand(session, "isready");
                sendCommand(session, "setoption name MultiPV value " + currentMultiPv);
                sendCommand(session, "isready");
                sendCommand(session, "go infinite");
            }
        };
    }

    // Propagate MultiPV edits to the matching catalog engine and analysis selection.
    private void syncCatalogMultiPv(Engine source, int multiPv) {
        if (source == null) {
            return;
        }

        if (model.engines != null) {
            int idx = model.engines.indexOf(source);
            if (idx >= 0) {
                model.engines.get(idx).setMultiPV(multiPv);
            }
        }

        if (model.selectedAnalysisEngine != null && model.selectedAnalysisEngine.equals(source)) {
            model.selectedAnalysisEngine.setMultiPV(multiPv);
        }

        if (model.activeEngine != null && model.activeEngine.equals(source)) {
            model.activeEngine.setMultiPV(multiPv);
        }
    }

    // Propagate Threads edits to the matching catalog engine and analysis selection.
    private void syncCatalogThreads(Engine source, int nrThreads) {
        if (source == null) {
            return;
        }

        if (model.engines != null) {
            int idx = model.engines.indexOf(source);
            if (idx >= 0) {
                model.engines.get(idx).setThreads(nrThreads);
            }
        }

        if (model.selectedAnalysisEngine != null && model.selectedAnalysisEngine.equals(source)) {
            model.selectedAnalysisEngine.setThreads(nrThreads);
        }

        if (model.activeEngine != null && model.activeEngine.equals(source)) {
            model.activeEngine.setThreads(nrThreads);
        }
    }

    public void sendNewPosition(GameSession session, String s) {
        if (session != null) {
            session.cancelPendingBookMove();
        }
        sendCommand(session, CMD_STOP);
        sendCommand(session, CMD_ISREADY);
        sendCommand(session, s);
    }

    public void sendNewPosition(String s) {
        sendNewPosition(model.getGameSession(), s);
    }

    public void uciGoMoveTime(GameSession session, int milliseconds) {
        sendCommand(session, "go movetime " + milliseconds);
    }

    public void uciGoMoveTime(int milliseconds) {
        uciGoMoveTime(model.getGameSession(), milliseconds);
    }

    public void uciGoInfinite(GameSession session) {
        sendCommand(session, "go infinite");
    }

    public void uciGoInfinite() {
        uciGoInfinite(model.getGameSession());
    }

    public void activateAnalysisMode() {
        activateAnalysisMode(model.getGameSession());
    }

    public void activateAnalysisMode(GameSession session) {
        if (session == null) {
            return;
        }
        session.setPreviousPlayMode(Model_JFXChess.MODE_ENTER_MOVES);
        stopEngine(session);
        Engine analysisEngine;
        if (session.getActiveEngine() != null && !session.getActiveEngine().isInternal() && !session.getActiveEngine().getName().equals(CONSTANTS.INTERNAL_ENGINE_NAME) && !(session.getActiveEngine() instanceof BotEngine)) {
            analysisEngine = session.getActiveEngine().makeCopy();
        } else {
            if (model.selectedAnalysisEngine == null) {
                return;
            }
            analysisEngine = model.selectedAnalysisEngine.makeCopy();
        }
        if (analysisEngine.supportsUciLimitStrength()) {
            analysisEngine.setUciLimitStrength(false);
        }
        session.setActiveEngine(analysisEngine);
        if (session == model.getGameSession()) {
            model.activeEngine = analysisEngine;
        }
        StartResult startResult = restartEngine(session, analysisEngine);
        if (startResult == StartResult.MISSING_BINARY && model.mainFrameRef != null) {
            handleMissingEngine(session);
            return;
        }
        setMultiPV(session, model.getMultiPv());
        session.setBlockGui(false);
        session.setMode(Model_JFXChess.MODE_ANALYSIS);
        if (startResult == StartResult.STARTED) {
            String fen = session.getGame().getUciPositionString();
            sendNewPosition(session, fen);
            uciGoInfinite(session);
        }
    }

    public ActionListener startAnalysisMode() {
        return e -> {
            activateAnalysisMode();
        };
    }

    public void activateEnterMovesMode() {
        activateEnterMovesMode(model.getGameSession());
    }

    public void activateEnterMovesMode(GameSession session) {
        if (session == null) {
            return;
        }
        stopEngine(session);
        session.setBlockGui(false);
        session.setMode(Model_JFXChess.MODE_ENTER_MOVES);
    }

    public ActionListener startEnterMovesMode() {
        return e -> {
            activateEnterMovesMode();
        };
    }

    public ActionListener toggleEngine(GameSession session) {
        return e -> {
            if (session == null) {
                return;
            }
            int currentMode = session.getMode();
            if (currentMode == Model_JFXChess.MODE_ANALYSIS
                    || currentMode == Model_JFXChess.MODE_PLAY_WHITE
                    || currentMode == Model_JFXChess.MODE_PLAY_BLACK
                    || currentMode == Model_JFXChess.MODE_PLAYOUT_POSITION
                    || currentMode == Model_JFXChess.MODE_GAME_ANALYSIS) {
                if (currentMode == Model_JFXChess.MODE_PLAY_WHITE || currentMode == Model_JFXChess.MODE_PLAY_BLACK) {
                    session.setPreviousPlayMode(currentMode);
                }
                activateEnterMovesMode(session);
            } else {
                int prevMode = session.getPreviousPlayMode();
                Engine eng = session.getActiveEngine();
                if (eng == null) {
                    eng = model.selectedPlayEngine;
                }
                if (prevMode == Model_JFXChess.MODE_PLAY_WHITE) {
                    activatePlayWhiteMode(session, eng);
                } else if (prevMode == Model_JFXChess.MODE_PLAY_BLACK) {
                    activatePlayBlackMode(session, eng);
                } else {
                    activateAnalysisMode(session);
                }
            }
        };
    }

    private void handleNewBoardPositionModeAnalysis() {
        handleNewBoardPositionModeAnalysis(model.getGameSession());
    }

    private void handleNewBoardPositionModeAnalysis(GameSession session) {
        if (session == null) {
            return;
        }
        String fen = session.getGame().getUciPositionString();
        sendNewPosition(session, fen);
        uciGoInfinite(session);
    }

    // Step full-game analysis on the originating session; stop on book moves or 0-ply games.
    private void handleNewBoardPositionModeGameAnalysis(GameSession session) {
        if (session == null) {
            return;
        }
        Game game = session.getGame();
        GameNode rootNode = game.getRootNode();
        GameNode currentNode = game.getCurrentNode();
        if (rootNode.isLeaf()) {
            finishGameAnalysis(session);
            return;
        }

        // Stop on opening book positions (except root, so non-book move 1 is still analyzed).
        long zobrist = currentNode.getBoard().getZobrist();
        if (currentNode != rootNode && model.extBook.inBook(zobrist)) {
            currentNode.setComment(COMMENT_LAST_BOOK_MOVE);
            session.markDirty();
            if (session == model.getGameSession()) {
                model.markTreeChange();
            }
            finishGameAnalysis(session);
            return;
        }

        String fen = game.getUciPositionString();
        sendNewPosition(session, fen);
        uciGoMoveTime(session, session.getGameAnalysisThinkTimeSecs() * MS_PER_SECOND);
    }

    private void finishGameAnalysis(GameSession session) {
        activateEnterMovesMode(session);
        if (session == model.getGameSession()) {
            model.setBlockGUI(false);
        }
        if (model.mainFrameRef != null) {
            JOptionPane.showMessageDialog(model.mainFrameRef, MSG_GAME_ANALYSIS_FINISHED);
        }
    }

    public void handleNewBoardPositionModePlayout() {
        handleNewBoardPositionModePlayout(model.getGameSession());
    }

    public void handleNewBoardPositionModePlayout(GameSession session) {
        if (session == null) {
            return;
        }
        String fen = session.getGame().getUciPositionString();
        sendNewPosition(session, fen);
        uciGoMoveTime(session, session.getComputerThinkTimeSecs() * 1000);
    }

    public ActionListener startNewGame() {
        return e -> {
            model.setShortcutsEnabled(false);
            DialogNewGame dlg = new DialogNewGame(model.mainFrameRef, I18n.tr("menu.newGame"));
            dlg.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
            dlg.setVisible(true);
            model.setShortcutsEnabled(true);
            int result = dlg.getSelection();
            if(result >= 0) {
                if(result == DialogNewGame.ENTER_ANALYSE) {
                    Game g = new Game();
                    Board b = new Board(true);
                    g.getRootNode().setBoard(b);
                    GameSession newSession = model.openGameInNewSession(g);
                    Engine analysisEngine = model.selectedAnalysisEngine.makeCopy();
                    newSession.setActiveEngine(analysisEngine);
                    newSession.setComputerThinkTimeSecs(3);
                    newSession.setFlipBoard(false);
                    newSession.goToNode(newSession.getGame().getRootNode().getId());
                    activateEnterMovesMode(newSession);
                }
                if(result == DialogNewGame.PLAY_BOT) {
                    model.setShortcutsEnabled(false);
                    DialogPlayBot dlgPlayBot = new DialogPlayBot(model.mainFrameRef, model.botEngines);
                    dlgPlayBot.setVisible(true);
                    model.setShortcutsEnabled(true);
                    if(dlgPlayBot.isConfirmed()) {
                        model.wasSaved = false;
                        Game g = new Game();
                        Board b;
                        if(dlgPlayBot.getPlayInitialPosition()) {
                            b = new Board(true);
                        } else {
                            b = model.getGame().getCurrentNode().getBoard().makeCopy();
                        }
                        g.getRootNode().setBoard(b);
                        BotEngine bot = model.botEngines.get(dlgPlayBot.getBotIndex()).makeCopy();
                        model.selectedPlayEngine = bot;
                        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy.MM.dd");
                        String formattedDate = LocalDate.now().format(formatter);
                        g.setHeader("Date", formattedDate);
                        g.setHeader("Event", "Training Game JFXChess");
                        if(dlgPlayBot.getPlayerColor() == CONSTANTS.WHITE) {
                            g.setHeader("White", "N.N.");
                            g.setHeader("Black", bot.getName());
                            g.setHeader("BlackElo", bot.getElo());
                            GameSession newSession = model.openGameInNewSession(g);
                            newSession.setActiveEngine(bot);
                            newSession.setComputerThinkTimeSecs(3);
                            newSession.setFlipBoard(false);
                            activatePlayWhiteMode(newSession, bot);
                        } else {
                            g.setHeader("Black", "N.N.");
                            g.setHeader("White", bot.getName());
                            g.setHeader("WhiteElo", bot.getElo());
                            GameSession newSession = model.openGameInNewSession(g);
                            newSession.setActiveEngine(bot);
                            newSession.setComputerThinkTimeSecs(3);
                            newSession.setFlipBoard(true);
                            activatePlayBlackMode(newSession, bot);
                        }
                    }
                }
                if(result == DialogNewGame.PLAY_UCI) {
                    model.setShortcutsEnabled(false);
                    DialogPlayEngine dlgUci = new DialogPlayEngine(model.mainFrameRef, model.engines);
                    dlgUci.setVisible(true);
                    model.setShortcutsEnabled(true);
                    boolean uciAccepted = dlgUci.isConfirmed();
                    if(uciAccepted) {
                        model.wasSaved = false;
                        Game g = new Game();
                        Board b;
                        if(dlgUci.getPlayInitialPosition()) {
                            b = new Board(true);
                        } else {
                            b = model.getGame().getCurrentNode().getBoard().makeCopy();
                        }
                        g.getRootNode().setBoard(b);
                        Engine uciEngine = model.engines.get(dlgUci.getSelectedEngineIdx()).makeCopy();
                        if(uciEngine.supportsUciLimitStrength()) {
                            int newElo = dlgUci.getElo();
                            if (newElo >= uciEngine.getMinUciElo()
                                    && newElo <= uciEngine.getMaxUciElo()) {
                                uciEngine.setUciElo(newElo);
                                uciEngine.setUciLimitStrength(true);
                            }
                        }
                        model.selectedPlayEngine = uciEngine;
                        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy.MM.dd");
                        String formattedDate = LocalDate.now().format(formatter);
                        g.setHeader("Date", formattedDate);
                        g.setHeader("Event", "Training Game JFXChess");
                        if(dlgUci.getPlayerColor() == CONSTANTS.WHITE) {
                            g.setHeader("White", "N.N.");
                            g.setHeader("Black", uciEngine.getName());
                            g.setHeader("BlackElo", String.valueOf(uciEngine.getUciElo()));
                            GameSession newSession = model.openGameInNewSession(g);
                            newSession.setActiveEngine(uciEngine);
                            newSession.setComputerThinkTimeSecs(3);
                            newSession.setFlipBoard(false);
                            activatePlayWhiteMode(newSession, uciEngine);
                        } else {
                            g.setHeader("Black", "N.N.");
                            g.setHeader("White", uciEngine.getName());
                            g.setHeader("WhiteElo", String.valueOf(uciEngine.getUciElo()));
                            GameSession newSession = model.openGameInNewSession(g);
                            newSession.setActiveEngine(uciEngine);
                            newSession.setComputerThinkTimeSecs(3);
                            newSession.setFlipBoard(true);
                            activatePlayBlackMode(newSession, uciEngine);
                        }
                    }
                }
            }
        };
    }

    public void activatePlayWhiteMode() {
        activatePlayWhiteMode(model.getGameSession(), model.selectedPlayEngine);
    }

    public void activatePlayWhiteMode(GameSession session, Engine engine) {
        activatePlayMode(session, engine, HumanSide.WHITE);
    }

    public void activatePlayBlackMode() {
        activatePlayBlackMode(model.getGameSession(), model.selectedPlayEngine);
    }

    public void activatePlayBlackMode(GameSession session, Engine engine) {
        activatePlayMode(session, engine, HumanSide.BLACK);
    }

    // Enter Play White or Play Black mode; query engine only on its turn when binary started.
    private void activatePlayMode(GameSession session, Engine engine, HumanSide humanSide) {
        if (session == null || engine == null) {
            return;
        }
        String gameOverMsg = getGameOverMessage(session);
        if (gameOverMsg != null) {
            activateEnterMovesMode(session);
            setSessionBlockGui(session, GuiLock.UNLOCK);
            if (model.mainFrameRef != null) {
                JOptionPane.showMessageDialog(model.mainFrameRef, gameOverMsg);
            }
            return;
        }

        Engine activeEngine = engine.makeCopy();
        if (!(activeEngine instanceof BotEngine)) {
            if (activeEngine.supportsUciLimitStrength()) {
                activeEngine.setUciLimitStrength(true);
            }
        }
        session.setActiveEngine(activeEngine);
        if (session == model.getGameSession()) {
            model.activeEngine = activeEngine;
        }

        StartResult startResult = restartEngine(session, activeEngine);
        if (startResult == StartResult.MISSING_BINARY && model.mainFrameRef != null) {
            handleMissingEngine(session);
            return;
        }

        boolean humanIsBlack = (humanSide == HumanSide.BLACK);
        boolean humanColor = humanIsBlack ? CONSTANTS.BLACK : CONSTANTS.WHITE;
        int playMode = humanIsBlack ? Model_JFXChess.MODE_PLAY_BLACK : Model_JFXChess.MODE_PLAY_WHITE;

        session.setFlipBoard(humanIsBlack);
        session.setHumanPlayerColor(humanColor);
        session.setMode(playMode);
        model.setDbSidebarState(SidebarState.COLLAPSED);

        Board currentBoard = session.getCurrentBoard();
        boolean engineTurn = currentBoard != null && currentBoard.turn != humanColor;
        if (startResult == StartResult.STARTED && engineTurn) {
            setSessionBlockGui(session, GuiLock.LOCK);
            handleNewBoardPositionModePlay(session);
        } else {
            setSessionBlockGui(session, GuiLock.UNLOCK);
        }
    }

    public void activatePlayoutPositionMode() {
        activatePlayoutPositionMode(model.getGameSession());
    }

    public void activatePlayoutPositionMode(GameSession session) {
        if (session == null || model.selectedAnalysisEngine == null) {
            return;
        }
        String gameOverMsg = getGameOverMessage(session);
        if (gameOverMsg != null) {
            activateEnterMovesMode(session);
            setSessionBlockGui(session, GuiLock.UNLOCK);
            if (model.mainFrameRef != null) {
                JOptionPane.showMessageDialog(model.mainFrameRef, gameOverMsg);
            }
            return;
        }

        Engine activeEngine = model.selectedAnalysisEngine.makeCopy();
        if (activeEngine.supportsUciLimitStrength()) {
            activeEngine.setUciLimitStrength(false);
        }
        session.setActiveEngine(activeEngine);
        if (session == model.getGameSession()) {
            model.activeEngine = activeEngine;
        }

        StartResult startResult = restartEngine(session, activeEngine);
        if (startResult == StartResult.MISSING_BINARY && model.mainFrameRef != null) {
            handleMissingEngine(session);
            return;
        }

        session.setFlipBoard(false);
        session.setMode(Model_JFXChess.MODE_PLAYOUT_POSITION);
        model.setDbSidebarState(SidebarState.COLLAPSED);

        if (startResult == StartResult.STARTED) {
            setSessionBlockGui(session, GuiLock.LOCK);
            handleNewBoardPositionModePlayout(session);
        } else {
            setSessionBlockGui(session, GuiLock.UNLOCK);
        }
    }

    // Revert to enter-moves mode and show an error dialog when an engine binary cannot start.
    private void handleMissingEngine(GameSession session) {
        activateEnterMovesMode(session);
        setSessionBlockGui(session, GuiLock.UNLOCK);
        if (model.mainFrameRef != null) {
            JOptionPane.showMessageDialog(model.mainFrameRef, MSG_ENGINE_START_FAILED,
                    TITLE_ENGINE_ERROR, JOptionPane.ERROR_MESSAGE);
        }
    }

    // Lock or unlock the target session's GUI, notifying model listeners when it is active.
    private void setSessionBlockGui(GameSession session, GuiLock lock) {
        boolean blocked = (lock == GuiLock.LOCK);
        if (session == model.getGameSession()) {
            model.setBlockGUI(blocked);
        } else {
            session.setBlockGui(blocked);
        }
    }

    public void activateGameAnalysisMode() {
        activateGameAnalysisMode(model.getGameSession());
    }

    // Start backwards full-game analysis on a single session using an isolated engine copy.
    private void activateGameAnalysisMode(GameSession session) {
        if (session == null) {
            return;
        }
        Game game = session.getGame();
        if (game.getRootNode().isLeaf()) {
            activateEnterMovesMode(session);
            if (session == model.getGameSession()) {
                model.setBlockGUI(false);
            }
            if (model.mainFrameRef != null) {
                JOptionPane.showMessageDialog(model.mainFrameRef, MSG_NO_MOVES_TO_ANALYZE);
            }
            return;
        }
        if (model.selectedAnalysisEngine == null) {
            return;
        }

        Engine analysisEngine = model.selectedAnalysisEngine.makeCopy();
        if (analysisEngine.supportsUciLimitStrength()) {
            analysisEngine.setUciLimitStrength(false);
        }
        if (analysisEngine.supportsMultiPV()) {
            analysisEngine.setMultiPV(GAME_ANALYSIS_MULTIPV);
        }
        session.setActiveEngine(analysisEngine);
        if (session == model.getGameSession()) {
            model.activeEngine = analysisEngine;
        }

        StartResult startResult = restartEngine(session, analysisEngine);
        if (startResult == StartResult.MISSING_BINARY && model.mainFrameRef != null) {
            handleMissingEngine(session);
            return;
        }
        setMultiPV(session, GAME_ANALYSIS_MULTIPV);

        game.removeAllComments();
        game.removeAllVariants();
        game.removeAllAnnotations();
        session.resetAnalysisState();

        session.setFlipBoard(false);
        setSessionBlockGui(session, GuiLock.LOCK);

        game.goToRoot();
        session.seekToEnd();
        if (game.getCurrentNode().getBoard().isCheckmate()) {
            session.setCurrentMate(CHECKMATE_MOVES);
        }
        session.setMode(Model_JFXChess.MODE_GAME_ANALYSIS);
        if (session == model.getGameSession()) {
            model.markTreeChange();
        }

        String fen = game.getUciPositionString();
        sendNewPosition(session, fen);
        uciGoMoveTime(session, session.getGameAnalysisThinkTimeSecs() * MS_PER_SECOND);
    }

    public ActionListener startGameAnalysisMode() {
        return e -> {
            model.setShortcutsEnabled(false);
            DialogGameAnalysis dlg = new DialogGameAnalysis(
                    model.mainFrameRef,
                    model.getGameAnalysisThinkTimeSecs(),
                    model.getGameAnalysisThreshold());
            dlg.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
            dlg.setVisible(true);
            model.setShortcutsEnabled(true);

            if(dlg.isConfirmed()) {
                model.setGameAnalysisForPlayer(dlg.getSelectedPlayer());
                model.setGameAnalysisThinkTimeSecs(dlg.getSecondsPerMove());
                model.setGameAnalysisThreshold(dlg.getThreshold());
                activateGameAnalysisMode();
            }
        };
    }

    public ActionListener startPlayoutPositionMode() {
        return e -> {
            activatePlayoutPositionMode();
        };
    }


    public void handleNewBoardPositionModePlay() {
        handleNewBoardPositionModePlay(model.getGameSession());
    }

    public void handleNewBoardPositionModePlay(GameSession session) {
        if (session == null) {
            return;
        }
        session.cancelPendingBookMove();
        // first check if we can apply a bookmove
        Board currentBoard = session.getGame().getCurrentNode().getBoard();
        long zobrist = currentBoard.getZobrist();
        int currentDepth = session.getGame().getCurrentNode().getDepth();
        boolean maxDepthReached = currentDepth > bookMaxPliesForEngine(session.getActiveEngine());

        String bookMove = model.extBook.getRandomMove(currentBoard);
        if ((bookMove != null) && (!maxDepthReached)) {
            // Delay book move on the Swing EDT so board/UI mutations stay thread-safe.
            long rawDelayMs = (long) session.getComputerThinkTimeSecs() * MS_PER_SECOND;
            int delayMs = (int) Math.max(0L, Math.min(rawDelayMs, Integer.MAX_VALUE));
            String bestmove = PREFIX_BESTMOVE_PIPE + bookMove + "|" + zobrist;
            session.scheduleBookMove(delayMs, () -> handleBestMove(session, bestmove));
        } else {
            String fen = session.getGame().getUciPositionString();
            sendNewPosition(session, fen);
            uciGoMoveTime(session, session.getComputerThinkTimeSecs() * MS_PER_SECOND);
        }
        if (session.getMode() == Model_JFXChess.MODE_PLAY_WHITE && session.getGame().getCurrentNode().getBoard().turn == CONSTANTS.BLACK) {
            session.setBlockGui(true);
            if (session == model.getGameSession()) {
                model.setBlockGUI(true);
            }
        }
        if (session.getMode() == Model_JFXChess.MODE_PLAY_BLACK && session.getGame().getCurrentNode().getBoard().turn == CONSTANTS.WHITE) {
            session.setBlockGui(true);
            if (session == model.getGameSession()) {
                model.setBlockGUI(true);
            }
        }
    }

    // Limit book knowledge for weak engines/bots, e.g. Elo 1400 -> 10 plies.
    // Bots carry Elo as string and never set UCI_LimitStrength.
    private static int bookMaxPliesForEngine(Engine eng) {
        if (eng == null) {
            return Integer.MAX_VALUE;
        }

        int elo = 0;
        if (eng instanceof BotEngine bot) {
            try {
                elo = Integer.parseInt(bot.getElo().trim());
            } catch (NumberFormatException | NullPointerException e) {
                return Integer.MAX_VALUE;
            }
        } else if (eng.getUciLimitStrength()) {
            elo = eng.getUciElo();
        }
        if (elo <= 0) {
            return Integer.MAX_VALUE;
        }

        for (int i = 0; i < BOOK_ELO_TIERS.length; i++) {
            if (elo <= BOOK_ELO_TIERS[i]) {
                return BOOK_MAX_PLIES[i];
            }
        }
        return Integer.MAX_VALUE;
    }

    private void addBestPv(String[] uciMoves) {
        addBestPv(model.getGameSession(), uciMoves);
    }

    private void addBestPv(GameSession session, String[] uciMoves) {
        if (session == null) {
            return;
        }
        GameNode currentNode = session.getGame().getCurrentNode();

        for (String uciMove : uciMoves) {
            try {
                GameNode next = new GameNode();
                Board board = currentNode.getBoard().makeCopy();
                Move m = new Move(uciMove);
                if (!board.isLegal(m)) {
                    break;
                }
                board.apply(m);
                next.setMove(m);
                next.setBoard(board);
                next.setParent(currentNode);
                // to avoid bugs when incoherent information is
                // given/received by the engine, do not add lines that already exist
                if (currentNode.getVariations().size() > 0) {
                    String mUciChild0 = currentNode.getVariation(0).getMove().getUci();
                    if (mUciChild0.equals(uciMove)) {
                        break;
                    }
                }
                currentNode.addVariation(next);
                currentNode = next;
            } catch (IllegalArgumentException e) {
                e.printStackTrace();
            }
        }
    }

    public void handleBestMove(String bestmove) {
        handleBestMove(model.getGameSession(), bestmove);
    }

    public void handleBestMove(GameSession session, String bestmove) {
        if (session == null || bestmove == null || bestmove.isEmpty()) {
            return;
        }
        int mode = session.getMode();
        if (mode == Model_JFXChess.MODE_ENTER_MOVES) {
            return;
        }
        String[] bestmoveItems = bestmove.split("\\|");
        if (bestmoveItems.length < MIN_BESTMOVE_FIELDS) {
            return;
        }

        String zobristString = bestmoveItems[bestmoveItems.length - 1].trim();
        long zobrist;
        try {
            zobrist = Long.parseLong(zobristString);
        } catch (NumberFormatException e) {
            return;
        }

        if (zobrist != session.getGame().getCurrentNode().getBoard().getZobrist()) {
            // if this bestmove is for a different position than the current,
            // it is a relict from thread/gui synchronisation mismatch; we just dismiss it
            return;
        }
        if (mode != Model_JFXChess.MODE_GAME_ANALYSIS
                && mode != Model_JFXChess.MODE_PLAYOUT_POSITION) {
            // Unlock GUI after a move in play/analysis modes;
            // game analysis and playout keep the session GUI locked until completion.
            setSessionBlockGui(session, GuiLock.UNLOCK);
        }

        if (mode == Model_JFXChess.MODE_PLAY_WHITE ||
                mode == Model_JFXChess.MODE_PLAY_BLACK  ||
                mode == Model_JFXChess.MODE_PLAYOUT_POSITION) {

            String moveField = bestmoveItems[1].trim();
            if (moveField.isEmpty()) {
                return;
            }
            String uci = moveField.split("\\s+")[0];
            if (uci.isEmpty() || UCI_NO_MOVE.equals(uci) || UCI_NULL_MOVE.equals(uci)) {
                return;
            }
            Move m;
            try {
                m = new Move(uci);
            } catch (IllegalArgumentException e) {
                return;
            }
            Board b = session.getGame().getCurrentNode().getBoard();
            if (b.isLegal(m)) {
                if (mode == Model_JFXChess.MODE_PLAY_WHITE && b.turn == CONSTANTS.BLACK) {
                    session.applyMove(m);
                    if (session == model.getGameSession()) {
                        model.notifySessionPositionChanged(session);
                    } else {
                        handleNewBoardPosition(session);
                    }
                } else if (mode == Model_JFXChess.MODE_PLAY_BLACK && b.turn == CONSTANTS.WHITE) {
                    session.applyMove(m);
                    if (session == model.getGameSession()) {
                        model.notifySessionPositionChanged(session);
                    } else {
                        handleNewBoardPosition(session);
                    }
                } else if (mode == Model_JFXChess.MODE_PLAYOUT_POSITION) {
                    session.applyMove(m);
                    if (session == model.getGameSession()) {
                        model.notifySessionPositionChanged(session);
                    } else {
                        handleNewBoardPosition(session);
                    }
                }
            }
        }

        if (mode == Model_JFXChess.MODE_GAME_ANALYSIS) {
            if (bestmoveItems.length < FULL_BESTMOVE_FIELDS) {
                return;
            }
            int parsedEval;
            int parsedMate;
            try {
                parsedEval = Integer.parseInt(bestmoveItems[2]);
                parsedMate = Integer.parseInt(bestmoveItems[5]);
            } catch (NumberFormatException e) {
                return;
            }

            Game game = session.getGame();
            GameNode currentNode = game.getCurrentNode();

            // Shift previous child-position evaluation before recording current node evaluation.
            session.shiftAnalysisToChild();
            session.setCurrentBestPv(bestmoveItems[3]);
            session.setCurrentBestEval(parsedEval);
            if (FLAG_TRUE.equals(bestmoveItems[4])) {
                session.setCurrentMate(parsedMate);
            } else {
                session.clearCurrentMate();
            }

            // Double check, since some engines misreport / report not quickly enough.
            if (currentNode.getBoard().isCheckmate()) {
                session.setCurrentMate(CHECKMATE_MOVES);
            }

            analyzeGameNode(session, currentNode, bestmoveItems[1]);

            session.markDirty();
            if (currentNode == game.getRootNode()) {
                if (session == model.getGameSession()) {
                    model.markTreeChange();
                }
                finishGameAnalysis(session);
                return;
            }

            session.goToParent();
            if (session == model.getGameSession()) {
                model.markTreeChange();
                model.notifySessionPositionChanged(session);
            } else {
                handleNewBoardPosition(session);
            }
        }

    }

    // Compare engine eval before vs after the mainline move and annotate mistakes/mate blunders.
    private void analyzeGameNode(GameSession session, GameNode currentNode, String bestMoveField) {
        if (currentNode.isLeaf()) {
            return;
        }
        boolean turn = currentNode.getBoard().turn;
        int forPlayer = session.getGameAnalysisForPlayer();
        boolean analyzeTurn = (forPlayer == Model_JFXChess.BOTH_PLAYERS)
                || (forPlayer == CONSTANTS.IWHITE && turn == CONSTANTS.WHITE)
                || (forPlayer == CONSTANTS.IBLACK && turn == CONSTANTS.BLACK);
        if (!analyzeTurn) {
            return;
        }

        boolean currentIsMate = session.isCurrentMate();
        boolean childIsMate = session.isChildMate();
        int currentEval = session.getCurrentBestEval();
        int childEval = session.getChildBestEval();
        int currentMate = session.getCurrentMateInMoves();
        int childMate = session.getChildMateInMoves();
        String currentBestPv = session.getCurrentBestPv();

        if (!currentIsMate && !childIsMate) {
            int centiPawnThreshold = (int) (session.getGameAnalysisThreshold() * CENTIPAWNS_PER_PAWN);
            boolean wMistake = turn == CONSTANTS.WHITE
                    && ((currentEval - childEval) >= centiPawnThreshold);
            boolean bMistake = turn == CONSTANTS.BLACK
                    && ((currentEval - childEval) <= -centiPawnThreshold);
            if (!wMistake && !bMistake) {
                return;
            }

            String uci = bestMoveField.trim().split("\\s+")[0];
            String nextMove = currentNode.getVariation(0).getMove().getUci();
            if (currentBestPv == null || currentBestPv.isBlank()) {
                return;
            }
            String[] pvMoves = currentBestPv.trim().split("\\s+");
            if (!uci.equals(nextMove) && pvMoves.length > 0 && pvMoves[0].equals(uci)) {
                annotateSideline(session, currentNode, currentBestPv,
                        formatEvalCp(childEval), formatEvalCp(currentEval));
            }
            return;
        }

        // EngineInfo.mate is side-to-move: +N = side to move mates, -N = gets mated.
        MateWinner mover = (turn == CONSTANTS.WHITE) ? MateWinner.WHITE : MateWinner.BLACK;
        MateWinner opponent = (turn == CONSTANTS.WHITE) ? MateWinner.BLACK : MateWinner.WHITE;

        if (currentIsMate && !childIsMate) {
            // Flag missed mate only when the moving side held forced mate (+N); ignore escaping -N.
            if (currentMate > 0) {
                annotateSideline(session, currentNode, currentBestPv,
                        formatEvalCp(childEval), formatMate(currentMate, mover));
            }
            return;
        }

        if (!currentIsMate && childIsMate) {
            // Flag blunder into mate only when opponent now has forced mate (+N); ignore forcing -N/0.
            if (childMate > 0) {
                annotateSideline(session, currentNode, currentBestPv,
                        formatMate(childMate, opponent), formatEvalCp(currentEval));
            }
            return;
        }

        // Both positions show mate: flag only when player held forced mate (+M) and allowed opponent mate (+N).
        if (currentMate > 0 && childMate > 0) {
            annotateSideline(session, currentNode, currentBestPv,
                    formatMate(childMate, opponent), formatMate(currentMate, mover));
        }
    }

    private void annotateSideline(GameSession session, GameNode node, String bestPv,
                                  String mainComment, String altComment) {
        if (bestPv == null || bestPv.isBlank()) {
            return;
        }
        String[] pvMoves = bestPv.trim().split("\\s+");
        addBestPv(session, pvMoves);

        ArrayList<GameNode> vars = node.getVariations();
        if (vars != null && vars.size() > 1) {
            node.getVariation(0).setComment(mainComment);
            node.getVariation(1).setComment(altComment);
        }
    }

    private String formatEvalCp(int centipawns) {
        NumberFormat nf = NumberFormat.getNumberInstance(Locale.ENGLISH);
        DecimalFormat decim = (DecimalFormat) nf;
        decim.applyPattern(EVAL_DECIMAL_PATTERN);
        return decim.format(centipawns / CENTIPAWNS_PER_PAWN);
    }

    private String formatMate(int mateMoves, MateWinner winner) {
        int moves = Math.abs(mateMoves);
        if (winner == MateWinner.WHITE) {
            return MATE_WHITE_PREFIX + moves;
        }
        return MATE_BLACK_PREFIX + moves;
    }

    public void handleNewEngineInfo(String s) {
        handleNewEngineInfo(model.getGameSession(), s);
    }

    public void handleNewEngineInfo(GameSession session, String s) {
        if (session == null || s == null) {
            return;
        }
        // we show info only during analysis, not when playing
        // against the bots/engine
        if (s.startsWith("INFO")) {
            if ((session.getMode() != Model_JFXChess.MODE_PLAY_BLACK) &&
                    (session.getMode() != Model_JFXChess.MODE_PLAY_WHITE)) {
                session.setCurrentEngineInfo(s);
                if (session == model.getGameSession()) {
                    model.setCurrentEngineInfo(s);
                }
            }
        }

        // if we get info from the engine but currently play against it,
        // just show some dummy info
        if ((session.getMode() == Model_JFXChess.MODE_PLAY_WHITE) || (session.getMode() == Model_JFXChess.MODE_PLAY_BLACK)) {
            if (session.getMode() == Model_JFXChess.MODE_PLAY_WHITE) {
                if (session.getGame().getCurrentNode().getBoard().turn == CONSTANTS.WHITE) {
                    String msg = playInfo.replace("MESSAGE", I18n.tr("engine.play.yourTurn.white"));
                    session.setCurrentEngineInfo(msg);
                    if (session == model.getGameSession()) {
                        model.setCurrentEngineInfo(msg);
                    }
                } else {
                    String msg = playInfo.replace("MESSAGE", I18n.tr("engine.play.thinking"));
                    session.setCurrentEngineInfo(msg);
                    if (session == model.getGameSession()) {
                        model.setCurrentEngineInfo(msg);
                    }
                }
            }
            if (session.getMode() == Model_JFXChess.MODE_PLAY_BLACK) {
                if (session.getGame().getCurrentNode().getBoard().turn == CONSTANTS.BLACK) {
                    String msg = playInfo.replace("MESSAGE", I18n.tr("engine.play.yourTurn.black"));
                    session.setCurrentEngineInfo(msg);
                    if (session == model.getGameSession()) {
                        model.setCurrentEngineInfo(msg);
                    }
                } else {
                    String msg = playInfo.replace("MESSAGE", I18n.tr("engine.play.thinking"));
                    session.setCurrentEngineInfo(msg);
                    if (session == model.getGameSession()) {
                        model.setCurrentEngineInfo(msg);
                    }
                }
            }
        }
        if (s.startsWith("BESTMOVE")) {
            handleBestMove(session, s);
        }
    }

    public void handleNewBoardPosition() {
        handleNewBoardPosition(model.getGameSession());
    }

    // Return a game-over description if the current position is checkmate, stalemate, or draw.
    private String getGameOverMessage(GameSession session) {
        if (session == null) {
            return null;
        }
        Board board = session.getCurrentBoard();
        if (board == null) {
            return null;
        }
        if (board.isCheckmate()) {
            return MSG_CHECKMATE;
        }
        if (board.isStalemate()) {
            return MSG_STALEMATE;
        }
        if (session.getGame().isThreefoldRepetition()) {
            return MSG_DRAW_THREEFOLD;
        }
        if (session.getGame().isInsufficientMaterial()) {
            return MSG_DRAW_INSUFFICIENT;
        }
        return null;
    }

    // Record numeric result and PGN [Result] header when a play or playout game terminates.
    private void applyGameOverResult(GameSession session, Board board) {
        Game game = session.getGame();
        if (board.isCheckmate()) {
            // White to move with no legal moves means Black delivered checkmate.
            if (board.turn == CONSTANTS.WHITE) {
                game.setResult(CONSTANTS.RES_BLACK_WINS);
                game.setHeader(HEADER_RESULT, RESULT_BLACK_WINS);
            } else {
                game.setResult(CONSTANTS.RES_WHITE_WINS);
                game.setHeader(HEADER_RESULT, RESULT_WHITE_WINS);
            }
            return;
        }
        game.setResult(CONSTANTS.RES_DRAW);
        game.setHeader(HEADER_RESULT, RESULT_DRAW);
    }

    public void handleNewBoardPosition(GameSession session) {
        if (session == null) {
            return;
        }
        session.cancelPendingBookMove();
        int mode = session.getMode();
        Board board = session.getGame().getCurrentNode().getBoard();
        boolean turn = board.turn;

        String gameOverMsg = getGameOverMessage(session);
        boolean isPlayOrPlayout = (mode == Model_JFXChess.MODE_PLAY_WHITE
                || mode == Model_JFXChess.MODE_PLAY_BLACK
                || mode == Model_JFXChess.MODE_PLAYOUT_POSITION);
        if (gameOverMsg != null && isPlayOrPlayout) {
            activateEnterMovesMode(session);
            applyGameOverResult(session, board);
            session.markDirty();
            if (session == model.getGameSession()) {
                model.markTreeChange();
            }
            if (model.mainFrameRef != null) {
                JOptionPane.showMessageDialog(model.mainFrameRef, gameOverMsg);
            }
            return;
        }

        if (mode == Model_JFXChess.MODE_ANALYSIS) {
            handleNewBoardPositionModeAnalysis(session);
        }
        if (mode == Model_JFXChess.MODE_GAME_ANALYSIS) {
            handleNewBoardPositionModeGameAnalysis(session);
        }
        if (mode == Model_JFXChess.MODE_PLAYOUT_POSITION) {
            handleNewBoardPositionModePlayout(session);
        }
        if ((mode == Model_JFXChess.MODE_PLAY_WHITE || mode == Model_JFXChess.MODE_PLAY_BLACK)
                && turn != session.getHumanPlayerColor()) {
            handleNewBoardPositionModePlay(session);
        }
    }


    public ActionListener editEngines() {
        return e -> {
            activateEnterMovesMode();
            int idxActiveEngine = model.engines.indexOf(model.activeEngine);
            model.setShortcutsEnabled(false);
            DialogEngines dlgEngines = new DialogEngines(model.mainFrameRef, model.engines, idxActiveEngine);
            dlgEngines.setVisible(true);
            model.setShortcutsEnabled(true);
            if (dlgEngines.isConfirmed()) {
                model.engines = dlgEngines.getEngines();
                model.activeEngine = dlgEngines.getSelectedEngine();
                model.selectedAnalysisEngine = model.activeEngine;
                GameSession currentSession = model.getGameSession();
                if (currentSession != null) {
                    currentSession.setActiveEngine(model.activeEngine.makeCopy());
                }
            }
        };
    }


    // Refresh active analysis or stop play/playout when a session's game is replaced.
    private void handleGameChanged() {
        listenToActiveEngineSession();
        GameSession session = model.getGameSession();
        if (session == null) {
            return;
        }

        Game currentGame = session.getGame();
        Game previousGame = trackedSessionGames.put(session, currentGame);
        if (previousGame == null || previousGame == currentGame) {
            return;
        }

        int mode = session.getMode();
        if (mode == Model_JFXChess.MODE_ANALYSIS) {
            handleNewBoardPositionModeAnalysis(session);
            return;
        }

        if (mode == Model_JFXChess.MODE_PLAY_WHITE
                || mode == Model_JFXChess.MODE_PLAY_BLACK
                || mode == Model_JFXChess.MODE_PLAYOUT_POSITION
                || mode == Model_JFXChess.MODE_GAME_ANALYSIS) {
            activateEnterMovesMode(session);
            setSessionBlockGui(session, GuiLock.UNLOCK);
        }
    }

    // this is to get the engine info thread safe as a String
    // via the evt new value
    // but also to listen to position changes that occur in the model
    @Override
    public void propertyChange(PropertyChangeEvent evt) {

        if (evt.getPropertyName().equals("engineInfoFromThread")) {
            handleNewEngineInfo((String) evt.getNewValue());
        }
        if (PROP_GAME_CHANGED.equals(evt.getPropertyName())) {
            handleGameChanged();
        }
        if (evt.getPropertyName().equals("currentGameNodeChanged")) {
            handleNewBoardPosition();
        }
        if (evt.getPropertyName().equals("treeChanged")) {
            // do nothing - we should only react, if the current game
            // node changed. This is always done, if the tree changes
        }

    }

    public ActionListener changeNrThreads() {
        return changeNrThreads(model.getGameSession());
    }

    public ActionListener changeNrThreads(GameSession session) {
        return e -> {
            GameSession targetSession = session;
            if (targetSession == null) {
                targetSession = model.getGameSession();
            }
            if (targetSession == null) {
                return;
            }
            if (!targetSession.isBlockGui()) {
                Engine activeEngine = targetSession.getActiveEngine();
                if (activeEngine == null && model.selectedAnalysisEngine != null) {
                    activeEngine = model.selectedAnalysisEngine.makeCopy();
                    targetSession.setActiveEngine(activeEngine);
                    if (targetSession == model.getGameSession()) {
                        model.activeEngine = activeEngine;
                    }
                }
                if (activeEngine != null && activeEngine.supportsMultiThread()) {
                    activateEnterMovesMode(targetSession);
                    int currentNrThreads = activeEngine.getNrThreads();
                    int maxCpusAvail = model.maxCpus - 1;
                    if (maxCpusAvail <= 0) {
                        maxCpusAvail = 1;
                    }
                    int minThreads = 1;
                    int maxThreads = Math.max(minThreads, Math.min(maxCpusAvail, activeEngine.getMaxThreads()));
                    int initialThreads = Math.max(minThreads, Math.min(maxThreads, currentNrThreads));
                    DialogThreads dlgThreads;
                    model.setShortcutsEnabled(false);
                    try {
                        dlgThreads = new DialogThreads(model.mainFrameRef, minThreads, maxThreads, initialThreads);
                        dlgThreads.setVisible(true);
                    } finally {
                        model.setShortcutsEnabled(true);
                    }
                    if (dlgThreads.isConfirmed()) {
                        int newNrThreads = dlgThreads.getNrThreads();
                        if (newNrThreads != currentNrThreads) {
                            activeEngine.setThreads(newNrThreads);
                            if (targetSession == model.getGameSession()
                                    && model.activeEngine != null
                                    && model.activeEngine.equals(activeEngine)) {
                                model.setNrThreads(newNrThreads);
                            }
                            syncCatalogThreads(activeEngine, newNrThreads);
                        }
                    }
                }
            }
        };
    }

}
