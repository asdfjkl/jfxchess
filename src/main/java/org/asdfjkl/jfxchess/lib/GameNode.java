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

import java.util.ArrayList;
import java.util.Collections;

public class GameNode {

    static int id;
    private final int nodeId;
    private Board board = null;
    private Move move = null; // move leading to this node
    private GameNode parent = null;
    private String comment;
    private String sanCache;
    private final ArrayList<GameNode> variations;
    private ArrayList<Integer> nags;
    private ArrayList<ColoredField> coloredFields;
    private ArrayList<Arrow> arrows;

    protected static int initId() {
        return id++;
    }

    public GameNode() {
        this.nodeId = initId();
        this.variations = new ArrayList<GameNode>();
        this.nags = new ArrayList<Integer>();
        //this.board = new Board(true);
        //this.board.resetToStartingPosition();
        this.comment = "";
        this.sanCache = "";
    }

    public void addOrRemoveArrow(Arrow arrow) {
        if (arrow == null) {
            return;
        }
        if (arrows == null) {
            arrows = new ArrayList<Arrow>();
            arrows.add(arrow);
            return;
        }

        // Same endpoints + same color toggles off; different color replaces in place.
        for (int i = 0; i < arrows.size(); i++) {
            Arrow existing = arrows.get(i);
            if (!existing.sameEndpoints(arrow)) {
                continue;
            }
            if (existing.color == arrow.color) {
                arrows.remove(i);
            } else {
                arrows.set(i, arrow);
            }
            return;
        }
        arrows.add(arrow);
    }

    public void putArrow(Arrow arrow) {
        if (arrow == null) {
            return;
        }
        if (arrows == null) {
            arrows = new ArrayList<Arrow>();
            arrows.add(arrow);
            return;
        }

        for (int i = 0; i < arrows.size(); i++) {
            if (arrows.get(i).sameEndpoints(arrow)) {
                arrows.set(i, arrow);
                return;
            }
        }
        arrows.add(arrow);
    }

    public void clearArrows() {
        if (arrows != null) {
            arrows.clear();
        }
    }

    public ArrayList<Arrow> getArrows() {
        if(arrows == null) {
            arrows = new ArrayList<Arrow>();
        }
        return arrows;
    }

    public void addOrRemoveColoredField(ColoredField coloredField) {
        if (coloredField == null) {
            return;
        }
        if (coloredFields == null) {
            coloredFields = new ArrayList<ColoredField>();
            coloredFields.add(coloredField);
            return;
        }

        // Same square + same color toggles off; different color replaces in place.
        for (int i = 0; i < coloredFields.size(); i++) {
            ColoredField existing = coloredFields.get(i);
            if (!existing.sameSquare(coloredField)) {
                continue;
            }
            if (existing.color == coloredField.color) {
                coloredFields.remove(i);
            } else {
                coloredFields.set(i, coloredField);
            }
            return;
        }
        coloredFields.add(coloredField);
    }

    public void putColoredField(ColoredField coloredField) {
        if (coloredField == null) {
            return;
        }
        if (coloredFields == null) {
            coloredFields = new ArrayList<ColoredField>();
            coloredFields.add(coloredField);
            return;
        }

        for (int i = 0; i < coloredFields.size(); i++) {
            if (coloredFields.get(i).sameSquare(coloredField)) {
                coloredFields.set(i, coloredField);
                return;
            }
        }
        coloredFields.add(coloredField);
    }

    public void clearColoredFields() {
        if (coloredFields != null) {
            coloredFields.clear();
        }
    }

    public void clearBoardMarkups() {
        clearColoredFields();
        clearArrows();
    }

    public boolean hasBoardMarkups() {
        boolean hasFields = coloredFields != null && !coloredFields.isEmpty();
        boolean hasArrows = arrows != null && !arrows.isEmpty();
        return hasFields || hasArrows;
    }


    public ArrayList<ColoredField> getColoredFields() {
        if(coloredFields == null) {
            coloredFields = new ArrayList<ColoredField>();
        }
        return coloredFields;
    }

    public int getId() {
        return this.nodeId;
    }

    public Board getBoard() {
        return this.board;
    }

    public void setBoard(Board b) {
        this.board = b;
    }

    public String getSan(Move m) {
        //return this.board.san(m) + "(" + m.getUci() +")";
        return this.board.san(m);
    }

    public String getSan() {
        if(this.sanCache.isEmpty() && this.parent != null) {
            this.sanCache = this.parent.getSan(this.move);
        }
        return this.sanCache;
    }

    public GameNode getParent() {
        return this.parent;
    }

    public Move getMove() {
        return this.move;
    }

    public void setMove(Move m) {
        this.move = m;
    }

    public void setParent(GameNode node) {
        this.parent = node;
    }

    public void setComment(String s) {
        this.comment = s;
    }

    public String getComment() {
        return this.comment;
    }

    public GameNode getVariation(int i) {
        if(this.variations.size() > i) {
            return this.variations.get(i);
        } else {
            throw new IllegalArgumentException("there are only "+this.variations.size() + " variations, but index "+i + "requested");
        }
    }

    public void deleteVariation(int i) {
        if(this.variations.size() > i) {
            this.variations.remove(i);
        } else {
            throw new IllegalArgumentException("there are only "+this.variations.size() + " variations, " +
                    "but index "+i + "requested for deletion");
        }
    }

    public ArrayList<GameNode> getVariations() {
        return this.variations;
    }

    public void addVariation(GameNode node) {
        this.variations.add(node);
    }

    public boolean hasVariations() {
        return this.variations.size() > 1;
    }

    public boolean hasChild() { return  this.variations.size() > 0; }

    public boolean isLeaf() {
        return this.variations.size() == 0;
    }

    public void addNag(int n) {
        int maUpperLimit = CONSTANTS.MOVE_ANNOTATION_UPPER_LIMIT;
        int paLowerLimit = CONSTANTS.POSITION_ANNOTATION_LOWER_LIMIT;
        int paUpperLimit = CONSTANTS.POSITION_ANNOTATION_UPPER_LIMIT;    
        if(!nags.contains(n)) {
            // if move annotation, first remove
            // old move annotation
            if(n > 0 && n <= maUpperLimit) {
                removeNagsInRange(1,maUpperLimit);
            }
            // same for position annotation
            if(n >= paLowerLimit && n <= paUpperLimit) {
                removeNagsInRange(paLowerLimit,paUpperLimit);
            }
            this.nags.add(n);
            sortNags();
        }
    }

    public ArrayList<Integer> getNags() {
        return this.nags;
    }

    public int getDepth() {
        if(this.parent == null) {
            return 0;
        } else {
            return this.parent.getDepth() + 1;
        }
    }

    public void removeNagsInRange(int start, int stop) {
        ArrayList<Integer> filteredNags = new ArrayList<>();
        for(Integer i : this.nags) {
            if(!(start <= i && i <= stop)) {
                filteredNags.add(i);
            }
        }
        this.nags = filteredNags;
    }

    private void sortNags() {
        Collections.sort(this.nags);
    }

}
