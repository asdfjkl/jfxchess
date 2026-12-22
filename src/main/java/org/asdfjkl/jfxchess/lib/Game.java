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
import java.util.HashMap;

public class Game {

    private GameNode root = null;
    private GameNode current = null;
    private int result;
    private boolean treeWasChanged;
    private boolean headerWasChanged;
    private boolean wasEcoClassified;
    private HashMap<String, String> pgnHeaders;

    public Game() {
        this.root = new GameNode();
        this.result = CONSTANTS.RES_UNDEF;
        this.current = this.root;
        this.treeWasChanged = false;
        this.headerWasChanged = false;
        this.wasEcoClassified = false;
        this.pgnHeaders = new HashMap<String,String>();
        this.pgnHeaders.put("Event", "");
        this.pgnHeaders.put("Site", "");
        this.pgnHeaders.put("Date", "");
        this.pgnHeaders.put("Round", "");
        this.pgnHeaders.put("White", "");
        this.pgnHeaders.put("Black", "");
        this.pgnHeaders.put("Result", "");
    }

    private boolean containsPositionRec(long positionHash, GameNode node, int currentPly, int maxHalfmove) {
        if (node == null || currentPly > maxHalfmove) {
            return false;
        }

        if (node.getBoard() != null && node.getBoard().getPositionHash() == positionHash) {
            return true;
        }

        // Stop descending once ply depth from root reaches maxHalfmove.
        if (currentPly >= maxHalfmove) {
            return false;
        }

        for (GameNode var_i : node.getVariations()) {
            if (containsPositionRec(positionHash, var_i, currentPly + 1, maxHalfmove)) {
                return true;
            }
        }
        return false;
    }

    public boolean containsPosition(long positionHash, int minHalfmove, int maxHalfmove) {
        GameNode current = this.getRootNode();
        int currentPly = 0;

        for (int i = 0; i < minHalfmove - 1; i++) {
            if (!current.hasChild()) {
                return false;
            }
            current = current.getVariation(0);
            currentPly++;
        }

        return containsPositionRec(positionHash, current, currentPly, maxHalfmove);
    }

    private GameNode findNodeByIdRec(int id, GameNode node) {
        if(node.getId() == id) {
            return node;
        } else {
            for(GameNode var_i : node.getVariations()) {
                GameNode result = this.findNodeByIdRec(id, var_i);
                if(result != null) {
                    return result;
                }
            }
        }
        return null;
    }

    public GameNode findNodeById(int id) {
        GameNode current = this.getRootNode();
        GameNode result = this.findNodeByIdRec(id, current);
        if(result == null) {
            throw new IllegalArgumentException("node with id "+id+" doesn't exist!");
        } else {
            return result;
        }
    }

    private ArrayList<Integer> getAllIds(GameNode node) {

        ArrayList<Integer> ids = new ArrayList<>();
        ids.add(node.getId());
        for(GameNode nodeI : node.getVariations()) {
            ids.addAll(getAllIds(nodeI));
        }
        return ids;
    }

    public ArrayList<Integer> getAllIds() {
        return getAllIds(getRootNode());
    }

    public boolean isTreeChanged() {
        return this.treeWasChanged;
    }

    public void setTreeWasChanged(boolean status) {
        this.treeWasChanged = status;
    }

    public boolean isHeaderChanged() { return headerWasChanged; }

    public void setHeaderWasChanged(boolean state) { headerWasChanged = state; }

    public void setHeader(String tag, String value) {
        this.pgnHeaders.put(tag, value);
    }

    public String getHeader(String tag) {
        String value = this.pgnHeaders.get(tag);
        if(value == null) {
            return "";
        } else {
            return value;
        }
    }

    public String getVersusTitle() {
        return PgnGameInfo.formatVersusTitle(getHeader("White"), getHeader("Black"));
    }

    public void resetHeaders() {
        this.pgnHeaders = new HashMap<String, String>();
    }

    public ArrayList<String> getTags() {
        ArrayList<String> tags = new ArrayList<String>();
        tags.addAll(this.pgnHeaders.keySet());
        return tags;
    }

    public HashMap<String,String> getPgnHeaders() {
        return pgnHeaders;
    }

    public void setPgnHeaders(HashMap<String,String> pgnHeaders) {
        this.pgnHeaders = pgnHeaders;
    }

    public GameNode getRootNode() {
        return this.root;
    }

    public GameNode getEndNode() {
        GameNode temp = this.getRootNode();
        while(temp.getVariations().size() > 0) {
            temp = temp.getVariation(0);
        }
        return temp;
    }

    public GameNode getCurrentNode() {
        return this.current;
    }

    public int getResult() {
        return this.result;
    }

    public void setResult(int r) {
        this.result = r;
    }

    public boolean applyMove(Move m) {
        boolean existsChild = false;
        for(GameNode var_i : this.current.getVariations()) {
            Move mi = var_i.getMove();
            if(m.from == mi.from && m.to == mi.to && m.promotionPiece == mi.promotionPiece) {
                existsChild = true;
                this.current = var_i;
                break;
            }
        }
        if(!existsChild) {
            GameNode current = this.getCurrentNode();
            Board bCurrent = current.getBoard();
            Board bChild = bCurrent.makeCopy();
            bChild.apply(m);
            GameNode newCurrent = new GameNode();
            newCurrent.setBoard(bChild);
            newCurrent.setMove(m);
            newCurrent.setParent(current);
            current.getVariations().add(newCurrent);
            this.current = newCurrent;
            this.treeWasChanged = true;
            return true;
        } else {
            return false;
        }
    }

    public void setCurrent(GameNode newCurrent) {
        this.current = newCurrent;
    }

    public void setRoot(GameNode newRoot) {
        this.root = newRoot;
    }

    public void goToMainLineChild() {
        if(this.current.getVariations().size() > 0) {
            this.current = this.current.getVariation(0);
        }
    }

    public void goToChild(int idxChild) {
        if(this.current.getVariations().size() > idxChild) {
            this.current = this.current.getVariation(idxChild);
        }
    }

    public void goToParent() {
        if(this.current.getParent() != null) {
            this.current = this.current.getParent();
        }
    }

    public void goToRoot() {
        this.current = this.root;
    }

    public void goToEnd() {
        GameNode temp = this.root;
        while(temp.getVariations().size() > 0) {
            temp = temp.getVariation(0);
        }
        this.current = temp;
    }

    public void moveUp(GameNode node) {
        if(node.getParent() != null) {
            GameNode parent = node.getParent();
            int i = parent.getVariations().indexOf(node);
            if (i > 0) {
                parent.getVariations().remove(i);
                parent.getVariations().add(i - 1, node);
            }
            this.treeWasChanged = true;
        }
    }

    public void moveDown(GameNode node) {
        if(node.getParent() != null) {
            GameNode parent = node.getParent();
            int i = parent.getVariations().indexOf(node);
            if(i < parent.getVariations().size() -1) {
                parent.getVariations().remove(i);
                parent.getVariations().add(i+1,node);
            }
            this.treeWasChanged = true;
        }
    }

    public void delVariant(GameNode node) {
        // go up the variation until we
        // find the root of the variation
        GameNode child = node;
        GameNode variationRoot = node;
        while (variationRoot.getParent() != null && variationRoot.getParent().getVariations().size() == 1) {
            child = variationRoot;
            variationRoot = variationRoot.getParent();
        }
        int idx = -1;
        // one more to get the actual root
        if (variationRoot.getParent() != null) {
            child = variationRoot;
            variationRoot = variationRoot.getParent();
            idx = variationRoot.getVariations().indexOf(child);
        }
        if (idx != -1) {
            variationRoot.getVariations().remove(idx);
            this.current = variationRoot;
        }
    }

    public void delBelow(GameNode node) {
        node.getVariations().clear();
        this.current = node;
    }


    public void removeCommentRec(GameNode node) {
        node.setComment("");
        for(GameNode var_i : node.getVariations()) {
            this.removeCommentRec(var_i);
        }
    }

    public void removeAllComments() {
        this.removeCommentRec(this.getRootNode());
    }

    public void goToLeaf() {
        while(!current.isLeaf()) {
            this.goToChild(0);
        }
    }

    public void removeAllAnnotationsRec(GameNode node) {
        node.removeNagsInRange(0, CONSTANTS.POSITION_ANNOTATION_UPPER_LIMIT);
        for(GameNode var_i : node.getVariations()) {
            this.removeAllAnnotationsRec(var_i);
        }
    }

    public void removeAllAnnotations() { this.removeAllAnnotationsRec(this.getRootNode()); }

    private void removeBoardMarkupsRec(GameNode node) {
        node.clearBoardMarkups();
        for (GameNode var_i : node.getVariations()) {
            this.removeBoardMarkupsRec(var_i);
        }
    }

    public void removeAllBoardMarkups() {
        this.removeBoardMarkupsRec(this.getRootNode());
    }

    public void resetWithNewRootBoard(Board newRootBoard) {
        GameNode oldRoot = this.getRootNode();
        this.delBelow(oldRoot);
        GameNode newRoot = new GameNode();
        newRoot.setBoard(newRootBoard);
        this.setRoot(newRoot);
        this.setCurrent(newRoot);
        this.result = CONSTANTS.RES_UNDEF;
        this.clearHeaders();
        this.treeWasChanged = true;
    }

    public void removeAllVariants() {
        GameNode temp = this.getRootNode();
        int size = temp.getVariations().size();
        while(size > 0) {
            GameNode main = temp.getVariations().get(0);
            temp.getVariations().clear();
            temp.getVariations().add(main);
            temp = main;
            size = temp.getVariations().size();
        }
        this.current = this.getRootNode();
    }

    public void clearHeaders() {
        this.pgnHeaders.clear();
        this.pgnHeaders.put("Event", "");
        this.pgnHeaders.put("Date", "");
        this.pgnHeaders.put("Round", "");
        this.pgnHeaders.put("White", "");
        this.pgnHeaders.put("Black", "");
        this.pgnHeaders.put("Result", "*");
    }

    public int countHalfmoves() {
        int halfmoves = 0;
        GameNode temp = this.root;
        while(temp.getVariations().size() > 0) {
            temp = temp.getVariation(0);
            halfmoves += 1;
        }
        return halfmoves;
    }

    public boolean isThreefoldRepetition() {

        int counter = 1;
        long zobrist = current.getBoard().getZobrist();
        GameNode temp = this.current;
        while(temp.getParent() != null) {
            temp = temp.getParent();
            long tempZobrist = temp.getBoard().getZobrist();
            if(tempZobrist == zobrist) {
                counter++;
            }
            if(counter >= 3) {
                return true;
            }
        }
        return false;
    }

    public String getUciPositionString() {
        StringBuilder sb = new StringBuilder();
        GameNode node = current;
        while(node.getParent() != null) {
            String uci = node.getMove().getUci();
            if(uci != "0000") {
                sb.insert(0, uci +  " ");
            } else {
                break;
            }
            node = node.getParent();
        }
        if(node.getBoard().isInitialPosition()) {
            if(sb.length() == 0) {
                return "position startpos";
            } else{
                sb.insert(0, "position startpos moves ");
            }
        } else {
            if(sb.length() == 0) {
                return "position fen " + node.getBoard().fen();
            } else {
                sb.insert(0, "position fen " + node.getBoard().fen() + " moves ");
            }
        }
        return sb.toString();
    }

    public boolean isInsufficientMaterial() {
        if (current != null && current.getBoard() != null)
            return current.getBoard().isInsufficientMaterial();
        return false;
    }

}
