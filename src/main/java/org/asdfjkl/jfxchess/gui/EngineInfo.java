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
import org.asdfjkl.jfxchess.lib.CONSTANTS;
import org.asdfjkl.jfxchess.lib.Move;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class EngineInfo {

    private static final String POS_FEN_PREFIX = "position fen ";
    private static final String POS_STARTPOS_PREFIX = "position startpos";
    private static final String INFO_STRING_PREFIX = "info string";
    private static final int MULTIPV_VAL_OFFSET = 8;
    private static final int NPS_VAL_OFFSET = 4;
    private static final int HASHFULL_VAL_OFFSET = 9;
    private static final int TBHITS_VAL_OFFSET = 7;
    private static final int SELDEPTH_VAL_OFFSET = 9;
    private static final int DEPTH_VAL_OFFSET = 6;
    private static final int SCORECP_VAL_OFFSET = 9;
    private static final int MATE_VAL_OFFSET = 11;
    private static final int CURRMOVE_VAL_OFFSET = 9;
    private static final int PV_PREFIX_LEN = 2;
    private static final int IDNAME_VAL_OFFSET = 8;
    private static final long NPS_TO_KNPS_DIVISOR = 1000L;

    final Pattern SCORECP        = Pattern.compile("score\\scp\\s-{0,1}(\\d)+");
    final Pattern NPS            = Pattern.compile("nps\\s(\\d)+");
    final Pattern SELDEPTH       = Pattern.compile("seldepth\\s(\\d)+");
    final Pattern DEPTH          = Pattern.compile("depth\\s(\\d)+");
    final Pattern MATE           = Pattern.compile("score\\smate\\s-{0,1}(\\d)+");
    final Pattern CURRMOVENUMBER = Pattern.compile("currmovenumber\\s(\\d)+");
    final Pattern CURRMOVE       = Pattern.compile("currmove\\s[a-z]\\d[a-z]\\d[a-z]{0,1}");
    final Pattern BESTMOVE       = Pattern.compile("bestmove\\s[a-z]\\d[a-z]\\d[a-z]{0,1}");
    final Pattern PV             = Pattern.compile("pv(\\s+[a-z]\\d[a-z]\\d[a-z]{0,1})+");
    final Pattern POS            = Pattern.compile("position\\s");
    final Pattern IDNAME         = Pattern.compile("id\\sname ([^\n]+)");
    final Pattern MOVE           = Pattern.compile("\\s[a-z]\\d[a-z]\\d([a-z]{0,1})\\s");
    final Pattern MOVES          = Pattern.compile("\\s[a-z]\\d[a-z]\\d([a-z]{0,1})");
    final Pattern MULTIPV        = Pattern.compile("multipv\\s(\\d)+");
    final Pattern HASHFULL       = Pattern.compile("hashfull\\s(\\d)+");
    final Pattern TBHITS         = Pattern.compile("tbhits\\s(\\d)+");

    String id = "";
    int strength = -1;
    int fullMoveNumber = 1;
    int halfmoves = 0;
    String currentMove = "";
    long nps = 0L;
    int hashFull = -1;
    long tbHits = -1L;
    int selDepth = -1;
    int depth = -1;
    boolean flipEval = false;

    boolean limitedStrength = false;

    ArrayList<String> pvList;
    final ArrayList<String> pvSan;
    final ArrayList<Integer> score;
    final ArrayList<Integer> mate;
    final ArrayList<Boolean> seesMate;
    final ArrayList<String> pvUci;

    boolean turn = CONSTANTS.WHITE;
    String fen = "";

    volatile int nrPvLines = 1;

    long zobrist = 0;

    String bestmove = "";

    public EngineInfo() {

        pvList = new ArrayList<>();
        pvSan = new ArrayList<>();
        score = new ArrayList<>();
        mate = new ArrayList<>();
        seesMate = new ArrayList<>();
        pvUci = new ArrayList<>();

        for(int i=0;i<Model_JFXChess.MAX_PV;i++ ) {
            pvSan.add("");
            score.add(0);
            mate.add(0);
            seesMate.add(false);
            pvUci.add("");
        }

    }

    public void clear() {
        id = "";
        strength = -1;
        limitedStrength = false;
        fullMoveNumber = 1;
        halfmoves = 0;
        currentMove = "";
        nps = 0L;
        hashFull = -1;
        tbHits = -1L;
        selDepth = -1;
        depth = -1;
        flipEval = false;

        pvList.clear();
        pvSan.clear();
        pvUci.clear();
        score.clear();
        mate.clear();
        seesMate.clear();

        turn = CONSTANTS.WHITE;

        fen = "";
        zobrist = 0L;
        bestmove = "";

        for(int i=0;i<Model_JFXChess.MAX_PV;i++ ) {
            pvSan.add("");
            pvUci.add("");
            score.add(0);
            mate.add(0);
            seesMate.add(false);
        }
    }

    // Clear stale per-position search state when switching to a new position.
    private void resetSearchState() {
        depth = 0;
        selDepth = 0;
        currentMove = "";
        bestmove = "";
        pvList.clear();
        for (int i = 0; i < Model_JFXChess.MAX_PV; i++) {
            pvUci.set(i, "");
            pvSan.set(i, "");
            score.set(i, 0);
            mate.set(i, 0);
            seesMate.set(i, false);
        }
    }

    private void applyBoardState(Board board) {
        this.turn = board.turn;
        this.fen = board.fen();
        this.halfmoves = board.halfmoveClock;
        this.fullMoveNumber = board.fullmoveNumber;
        this.zobrist = board.getZobrist();
        resetSearchState();
    }

    public void setFen(String uciSetPosition) {
        if (uciSetPosition == null) {
            return;
        }
        if (uciSetPosition.startsWith(POS_FEN_PREFIX)) {
            String[] s_fen_moves = uciSetPosition.split("moves");
            if (s_fen_moves.length > 0 && s_fen_moves[0].length() >= POS_FEN_PREFIX.length()) {
                String strFen = s_fen_moves[0].substring(POS_FEN_PREFIX.length()).trim();
                Board board;
                try {
                    board = new Board(strFen);
                } catch (IllegalArgumentException e) {
                    return;
                }
                if (s_fen_moves.length > 1) {
                    String[] uciMoves = s_fen_moves[1].split(" ");
                    for (String uciMove : uciMoves) {
                        String uci = uciMove.trim();
                        try {
                            Move m = new Move(uci);
                            board.apply(m);
                        } catch (IllegalArgumentException e) {
                            continue;
                        }
                    }
                }
                applyBoardState(board);
            }
            return;
        }
        if (uciSetPosition.startsWith(POS_STARTPOS_PREFIX)) {
            Board board = new Board(true);
            if (uciSetPosition.contains("moves")) {
                String[] spl = uciSetPosition.split("moves");
                if (spl.length > 1) {
                    String[] uciMoves = spl[1].split(" ");
                    for (String uciMove : uciMoves) {
                        String uci = uciMove.trim();
                        try {
                            Move m = new Move(uci);
                            board.apply(m);
                        } catch (IllegalArgumentException e) {
                            continue;
                        }
                    }
                }
            }
            applyBoardState(board);
        }
    }

    private int getInt(Pattern p, String line, int numberIndex, int previousVal) {
        Matcher m = p.matcher(line);
        if (m.find()) {
            String s = m.group();
            try {
                return Integer.parseInt(s.substring(numberIndex));
            } catch (NumberFormatException ignored) {
                return previousVal;
            }
        }
        return previousVal;
    }

    private long getLong(Pattern p, String line, int numberIndex, long previousVal) {
        Matcher m = p.matcher(line);
        if (m.find()) {
            String s = m.group();
            try {
                return Long.parseLong(s.substring(numberIndex));
            } catch (NumberFormatException ignored) {
                return previousVal;
            }
        }
        return previousVal;
    }

    public void update(String engineFeedback) {
        if (engineFeedback == null || engineFeedback.isEmpty()) {
            return;
        }

        String[] lines = engineFeedback.split("\n");

        for (int i = 0; i < lines.length; i++) {

            String line = lines[i];
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith(INFO_STRING_PREFIX)) {
                continue;
            }

            int multiPv = 0;
            Matcher matchPVIdx = MULTIPV.matcher(line);
            if (matchPVIdx.find()) {
                String sMultiPV = matchPVIdx.group();
                try {
                    multiPv = Integer.parseInt(sMultiPV.substring(MULTIPV_VAL_OFFSET)) - 1;
                } catch (NumberFormatException ignored) {
                    continue;
                }
                if (multiPv < 0 || multiPv >= Model_JFXChess.MAX_PV) {
                    continue;
                }
            }

            nps = getLong(NPS, line, NPS_VAL_OFFSET, nps);
            hashFull = getInt(HASHFULL, line, HASHFULL_VAL_OFFSET, hashFull);
            tbHits = getLong(TBHITS, line, TBHITS_VAL_OFFSET, tbHits);
            selDepth = getInt(SELDEPTH, line, SELDEPTH_VAL_OFFSET, selDepth);
            depth = getInt(DEPTH, line, DEPTH_VAL_OFFSET, depth);

            // update score value. need to be careful about
            // - vs +, since engine reports always positive values
            Matcher matchScoreCP = SCORECP.matcher(line);
            if (matchScoreCP.find()) {
                String sScore = matchScoreCP.group();
                try {
                    int dScore = Integer.parseInt(sScore.substring(SCORECP_VAL_OFFSET));
                    if (this.turn == CONSTANTS.BLACK) {
                        score.set(multiPv, -dScore);
                    } else {
                        score.set(multiPv, dScore);
                    }
                    seesMate.set(multiPv, false);
                } catch (NumberFormatException ignored) {
                }
            }

            Matcher matchMate = MATE.matcher(line);
            if (matchMate.find()) {
                String sMate = matchMate.group();
                try {
                    mate.set(multiPv, Integer.parseInt(sMate.substring(MATE_VAL_OFFSET)));
                    seesMate.set(multiPv, true);
                } catch (NumberFormatException ignored) {
                }
            }

            Matcher matchCurrMove = CURRMOVE.matcher(line);
            if (matchCurrMove.find()) {
                String sCurrMove = matchCurrMove.group();
                currentMove = sCurrMove.substring(CURRMOVE_VAL_OFFSET);
            }

            Matcher matchPV = PV.matcher(line);
            if (matchPV.find()) {
                String sMoves = matchPV.group().substring(PV_PREFIX_LEN).trim();
                // some engines (i.e. Stockfish 12) provide a deep line like
                // pv e2e4 e7e5 g1f3 b8c6 f1b5 a7a6 b5a4 g8f6 b1c3 f8c5 f3e5 c6e5 d2d4 c5b4 d4e5 f6e4 d1d4 e4c3 b2c3 b4e7 e1g1 e8g8 a4b3
                // and then afterwards
                // pv e2e4
                // pv e2e4
                // Which is not helpful to the user. we should check if the information given in this update
                // is just a subset of a previous line. If so, ignore this information w.r.t. to pv
                // i.e. only update if there is really no information
                if (!pvUci.get(multiPv).startsWith(sMoves)) {
                    pvUci.set(multiPv, sMoves);
                    ArrayList<String> moves = new ArrayList<>(Arrays.asList(sMoves.split("\\s+")));
                    if (multiPv == 0) {
                        pvList = moves;
                    }
                    updateSan(multiPv, moves);
                }
            }

            Matcher matchId = IDNAME.matcher(line);
            if (matchId.find()) {
                id = matchId.group().substring(IDNAME_VAL_OFFSET).split("\n")[0];
            }
        }
    }

    private void updateSan(int multiPvIndex, List<String> moves) {
        if (moves.isEmpty() || fen.isEmpty()) {
            return;
        }
        StringBuilder sb = new StringBuilder();
        Board b = new Board(fen);
        boolean whiteMoves = true;
        int moveNo = fullMoveNumber;
        if (turn == CONSTANTS.BLACK) {
            whiteMoves = false;
            sb.append(moveNo).append(". ...");
        }
        boolean addedMove = false;
        for (String moveUci : moves) {
            Move mi;
            try {
                mi = new Move(moveUci);
            } catch (IllegalArgumentException e) {
                break;
            }
            if (!b.isLegal(mi)) {
                break;
            }
            String san = b.san(mi);
            if (whiteMoves) {
                sb.append(" ").append(moveNo).append(". ").append(san);
            } else {
                sb.append(" ").append(san);
                moveNo++;
            }
            whiteMoves = !whiteMoves;
            addedMove = true;
            b.apply(mi);
        }
        pvSan.set(multiPvIndex, addedMove ? sb.toString() : "");
    }

    public String toHtml() {

        StringBuilder s = new StringBuilder();
        s.append("<table border=\"0\" cellspacing=\"0\" cellpadding=\"1\" width=\"100%\">" +
                "  <tr>" +
                "    <td>" +
                "      <table border=\"0\" cellspacing=\"0\" cellpadding=\"0\" width=\"50%\">" +
                "        <tr>");
        // Engine Id will be inserted by view to ensure that
        // the id of the selected engine is always shown, even
        // if it is currently not running
        s.append("<td>ENGINE_ID</td>");
        if(depth > 0) {
            s.append("<td>depth ").append(depth);
            if(!currentMove.isEmpty()) {
                s.append(" (").append(currentMove).append(")");
            }
        s.append("</td>");
        } else {
            s.append("<td></td>");
        }
        if (nps > 0) {
            s.append("<td>").append(nps / NPS_TO_KNPS_DIVISOR).append(" kn/s</td>");
        } else {
            s.append("<td></td>");
        }
        if (hashFull >= 0) {
            s.append("<td>").append(hashFull).append("</td>");
        } else {
            s.append("<td></td>");
        }
        if(tbHits > 0) {
            s.append("<td>").append(tbHits).append(" tbhits</td>");
        } else {
            s.append("<td></td>");
        }
        s.append("        </tr>" +
                "      </table>" +
                "    </td>" +
                "  </tr>" +
                "  <tr>" +
                "    <td>&nbsp;</td>" +
                "  </tr>");

        for(int i=0;i<Model_JFXChess.MAX_PV;i++) {
            if(i<nrPvLines) {
                s.append("<tr><td>");
                if(seesMate.get(i)) {
                    int nrMates = mate.get(i);
                    // if it is black's turn, we need to invert
                    // the #mates, since the evaluation is always
                    // from the side that is moving - but the GUI
                    // always writes + if white mates, and - if black mates
                    if(turn == CONSTANTS.BLACK) {
                        nrMates = -nrMates;
                    }
                    // if it is black's turn, and the engine
                    s.append("(#").append(nrMates).append(") ");
                } else {
                    //if(this->score != 0.0) {
                        DecimalFormat df = new DecimalFormat("#0.00", DecimalFormatSymbols.getInstance(Locale.US));
                        String floatScore = df.format(score.get(i) / 100.0);
                        // only add score if we have actually a line
                        if(!pvSan.get(i).isEmpty()) {
                            s.append("(").append(floatScore).append(") ");
                        }
                }
                if(!pvSan.get(i).isEmpty()) {
                    s.append(pvSan.get(i));
                }
                s.append("</td></tr>");
            }
        }
        s.append("</table>");
        return s.toString();
    }

    @Override
    public String toString() {

        // id (Level MAX) | zobrist curr pos | nps| hashfull | tbhits | current Move + depth | eval+line pv1 | .. pv2 | ...pv3 | ...pv4
        StringBuilder outStr = new StringBuilder();
        outStr.append("|");

        if(!id.isEmpty()) {
            if(limitedStrength) {
                outStr.append(id);
                outStr.append(" (Elo ").append(strength).append(")");
            } else {
                outStr.append(id);
            }
        }

        outStr.append("|");

        outStr.append(zobrist);

        outStr.append("|");

        if(nps != 0) {
            outStr.append(nps/1000.0d).append(" kn/s");
        }

        outStr.append("|");

        if(hashFull > -1) {
            outStr.append("hashfull " + hashFull);
        }

        outStr.append("|");

        if(tbHits > -1) {
            outStr.append("tbhits " + tbHits);
        }

        outStr.append("|");

        if(!this.currentMove.isEmpty()) {
            outStr.append(currentMove);
            outStr.append(" (depth ").append(depth).append("/").append(selDepth).append(")");
        }

        outStr.append("|");

        for(int i=0;i<Model_JFXChess.MAX_PV;i++) {
            if(i<nrPvLines) {
                if(seesMate.get(i)) {
                    int nrMates = mate.get(i);
                    // if it is black's turn, we need to invert
                    // the #mates, since the evaluation is always
                    // from the side that is moving - but the GUI
                    // always writes + if white mates, and - if black mates
                    if(turn == CONSTANTS.BLACK) {
                        nrMates = -nrMates;
                    }
                    // if it is black's turn, and the engine
                    outStr.append("(#").append(nrMates).append(") ");
                } else {
                    //if(this->score != 0.0) {
                    DecimalFormat df = new DecimalFormat("#0.00", DecimalFormatSymbols.getInstance(Locale.US));
                    String floatScore = df.format(score.get(i) / 100.0);
                    outStr.append("(").append(floatScore).append(") ");
                }
                if(!pvSan.get(i).isEmpty()) {
                    outStr.append(pvSan.get(i));
                }
            }
            outStr.append(("|"));
        }
        return outStr.toString();
    }

}