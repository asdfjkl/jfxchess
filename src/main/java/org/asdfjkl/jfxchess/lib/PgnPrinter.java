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

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;

public class PgnPrinter {

    private static final String TAG_EVENT = "Event";
    private static final String TAG_SITE = "Site";
    private static final String TAG_DATE = "Date";
    private static final String TAG_ROUND = "Round";
    private static final String TAG_WHITE = "White";
    private static final String TAG_BLACK = "Black";
    private static final String TAG_RESULT = "Result";
    private static final String TAG_SETUP = "SetUp";
    private static final String TAG_FEN = "FEN";
    private static final String SETUP_ENABLED = "1";

    private static final String[] SEVEN_TAG_ROSTER = {
        TAG_EVENT, TAG_SITE, TAG_DATE, TAG_ROUND, TAG_WHITE, TAG_BLACK, TAG_RESULT
    };

    StringBuilder pgn;
    StringBuilder currentLine;
    int variationDepth;
    boolean forceMoveNumber;

    public PgnPrinter() {
        this.pgn = new StringBuilder();
        this.currentLine = new StringBuilder();
        this.variationDepth = 0;
        this.forceMoveNumber = true;
    }

    private void reset() {
        this.pgn = new StringBuilder();
        this.currentLine = new StringBuilder();
        this.variationDepth = 0;
        this.forceMoveNumber = true;
    }

    private void flushCurrentLine() {
        if(this.currentLine.length() != 0) {
            this.pgn.append(this.currentLine.toString().trim());
            this.pgn.append("\n");
            this.currentLine.setLength(0);
        }
    }

    private void writeToken(String token) {
        if(80 - this.currentLine.length() < token.length()) {
            this.flushCurrentLine();
        }
        this.currentLine.append(token);
    }

    private void writeLine(String line) {
        this.flushCurrentLine();
        this.pgn.append(line.trim()).append("\n");
    }

    // Escapes PGN tag delimiters (\ and ") and replaces CR/LF with spaces so each tag stays single-line
    private static String escapeHeaderValue(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }

        StringBuilder escaped = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch == '\\' || ch == '"') {
                escaped.append('\\').append(ch);
            } else if (ch == '\r') {
                if (i + 1 < value.length() && value.charAt(i + 1) == '\n') {
                    i++;
                }
                escaped.append(' ');
            } else if (ch == '\n') {
                escaped.append(' ');
            } else {
                escaped.append(ch);
            }
        }

        return escaped.toString();
    }

    private static boolean isManagedTag(String tag) {
        if (TAG_SETUP.equals(tag) || TAG_FEN.equals(tag)) {
            return true;
        }

        for (String strTag : SEVEN_TAG_ROSTER) {
            if (strTag.equals(tag)) {
                return true;
            }
        }
        return false;
    }

    private void appendHeader(String name, String value) {
        pgn.append('[').append(name).append(" \"")
                .append(escapeHeaderValue(value)).append("\"]\n");
    }

    private void printHeaders(Game g) {
        for (String tag : SEVEN_TAG_ROSTER) {
            appendHeader(tag, g.getHeader(tag));
        }

        // Skip STR, SetUp, and FEN here so they are never emitted twice
        ArrayList<String> allTags = g.getTags();
        for (String tag : allTags) {
            if (isManagedTag(tag)) {
                continue;
            }
            appendHeader(tag, g.getHeader(tag));
        }

        // Emit [SetUp "1"] directly before [FEN "..."] only for non-initial root positions
        Board rootBoard = g.getRootNode().getBoard();
        if (!rootBoard.isInitialPosition()) {
            appendHeader(TAG_SETUP, SETUP_ENABLED);
            appendHeader(TAG_FEN, rootBoard.fen());
        }
    }

    private void printMove(GameNode node) {
        Board b = node.getParent().getBoard();
        if(b.turn == CONSTANTS.WHITE) {
            String tkn = Integer.toString(b.fullmoveNumber);
            tkn += ". ";
            this.writeToken(tkn);
        }
        else if(this.forceMoveNumber) {
            String tkn = Integer.toString(b.fullmoveNumber);
            tkn += "... ";
            this.writeToken(tkn);
        }
        this.writeToken(node.getSan() + " ");
        this.forceMoveNumber = false;
    }

    private void printNag(int nag) {
        String tkn = "$" + nag + " ";
        this.writeToken(tkn);
    }

    private void printResult(int result) {
        String res = "";
        if(result == CONSTANTS.RES_WHITE_WINS) {
            res += "1-0";
        } else if(result == CONSTANTS.RES_BLACK_WINS) {
            res += "0-1";
        } else if(result == CONSTANTS.RES_DRAW) {
            res += "1/2-1/2";
        } else {
            res += "*";
        }
        this.writeToken(res + " ");
    }

    private void beginVariation() {
        this.variationDepth++;
        String tkn = "( ";
        this.writeToken(tkn);
        this.forceMoveNumber = true;
    }

    private void endVariation() {
        this.variationDepth--;
        String tkn = ") ";
        this.writeToken(tkn);
        this.forceMoveNumber = true;
    }

    private void printComment(String comment) {
        String write = "{ " + comment.replace("}","").trim() + " } ";
        this.writeToken(write);
    }

    private void printGameContent(GameNode g) {

        Board b = g.getBoard();

        // first write mainline move, if there are variations
        int cntVar = g.getVariations().size();
        if(cntVar > 0) {
            GameNode mainVariation = g.getVariation(0);
            this.printMove(mainVariation);
            // write nags
            for(Integer ni : mainVariation.getNags()) {
                this.printNag(ni);
            }
            // write comments and board markups
            String mainComment = BoardMarkupCodec.formatComment(mainVariation);
            if (!mainComment.isEmpty()) {
                this.printComment(mainComment);
            }
        }

        // now handle all variations (sidelines)
        for(int i=1;i<cntVar;i++) {
            // first create variation start marker, and print the move
            GameNode var_i = g.getVariation(i);
            this.beginVariation();
            this.printMove(var_i);
            // next print nags
            for(Integer ni : var_i.getNags()) {
                this.printNag(ni);
            }
            // finally print comments and board markups
            String varComment = BoardMarkupCodec.formatComment(var_i);
            if (!varComment.isEmpty()) {
                this.printComment(varComment);
            }

            // recursive call for all children
            this.printGameContent(var_i);

            // print variation end
            this.endVariation();
        }

        // finally do the mainline
        if(cntVar > 0) {
            GameNode mainVariation = g.getVariation(0);
            this.printGameContent(mainVariation);
        }
    }

    public String printGame(Game g) {

        this.reset();

        this.printHeaders(g);

        this.writeLine("");
        GameNode root = g.getRootNode();

        // special case if the root node has a comment or board markups
        String rootComment = BoardMarkupCodec.formatComment(root);
        if (!rootComment.isEmpty()) {
            this.printComment(rootComment);
        }

        this.printGameContent(root);
        this.printResult(g.getResult());
        this.pgn.append(this.currentLine.toString());

        return this.pgn.toString();
    }

    public void writeGame(Game g, String filename) {

        BufferedWriter out = null;
        String pgn = this.printGame(g);
        try {
            out = Files.newBufferedWriter(Path.of(filename));
            out.write(pgn);
            out.close();
        } catch (IOException e) {
            e.printStackTrace();
        } finally {
             if(out != null) {
                 try {
                     out.close();
                 } catch (IOException e) {
                     e.printStackTrace();
                 }
             }
        }
    }

}

