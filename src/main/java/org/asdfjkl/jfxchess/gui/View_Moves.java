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

import org.asdfjkl.jfxchess.lib.CONSTANTS;
import org.asdfjkl.jfxchess.lib.GameNode;

import javax.swing.*;
import javax.swing.event.HyperlinkEvent;
import javax.swing.text.AttributeSet;
import javax.swing.text.DefaultHighlighter;
import javax.swing.text.Element;
import javax.swing.text.html.HTML;
import javax.swing.text.html.HTMLDocument;
import javax.swing.text.html.HTMLEditorKit;
import javax.swing.text.html.StyleSheet;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;

public class View_Moves extends JEditorPane implements PropertyChangeListener {

    private static final String NODE_HREF_PREFIX = "#";

    Model_JFXChess model;
    GameSession gameSession;
    Controller_UI controller_UI;
    Controller_Board controller_Board;

    public View_Moves(Model_JFXChess model,
                      GameSession gameSession,
                      Controller_UI controller_UI,
                      Controller_Board controller_Board) {

        this.model = model;
        this.gameSession = gameSession;
        this.controller_UI = controller_UI;
        this.controller_Board = controller_Board;

        model.addListener(this);

        putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);

        setContentType("text/html");
        HTMLEditorKit kit = new HTMLEditorKit();
        StyleSheet css = kit.getStyleSheet();
        css.addRule("a { text-decoration: none; }");
        setEditorKit(kit);
        setEditable(false);
        setFocusable(false);
        // Non-UIResource highlighter survives BasicTextUI.installDefaults() during theme switches.
        setHighlighter(new DefaultHighlighter());

        if (model.isUseCustomFontSizeMoveView()) {
            updateFontSize(model.getFontSizeMoveView());
        }

        // left click
        addHyperlinkListener(e -> {
            onLinkClick(e);
        });

        // right click
        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                if (SwingUtilities.isRightMouseButton(e)) {
                    handleRightClick(e);
                }
            }
        });
    }



    public void onLinkClick(HyperlinkEvent e) {
        if (gameSession.isBlockGui()) {
            return;
        }
        if (e == null || e.getEventType() != HyperlinkEvent.EventType.ACTIVATED) {
            return;
        }

        // Accept only move anchor fragments ("#<digits>"); ignore malformed or external links.
        String href = e.getDescription();
        Integer nodeId = null;
        if (href != null) {
            nodeId = parseNodeHref(href);
        } else if (e.getURL() != null) {
            nodeId = parseNodeId(e.getURL().getRef());
        }

        if (nodeId != null) {
            controller_Board.goToNode(nodeId);
        }
    }

    private void handleRightClick(MouseEvent e) {
        if (gameSession.isBlockGui()) {
            return;
        }
        JEditorPane pane = (JEditorPane) e.getSource();
        int pos = pane.viewToModel2D(e.getPoint());
        if (pos < 0 || !(pane.getDocument() instanceof HTMLDocument)) {
            return;
        }

        HTMLDocument doc = (HTMLDocument) pane.getDocument();
        Element element = doc.getCharacterElement(pos);
        AttributeSet attrs = element.getAttributes();
        AttributeSet anchor = (AttributeSet) attrs.getAttribute(HTML.Tag.A);
        if (anchor == null) {
            return;
        }

        Object rawHref = anchor.getAttribute(HTML.Attribute.HREF);
        if (!(rawHref instanceof String)) {
            return;
        }

        Integer nodeId = parseNodeHref((String) rawHref);
        if (nodeId == null) {
            return;
        }

        controller_Board.goToNode(nodeId);
        showContextMenu(e, nodeId);
    }

    // Parse a move href of the form "#<digits>" (e.g. "#42"); returns null if invalid.
    private static Integer parseNodeHref(String href) {
        if (href == null || !href.startsWith(NODE_HREF_PREFIX)) {
            return null;
        }
        return parseNodeId(href.substring(NODE_HREF_PREFIX.length()));
    }

    // Parse an ASCII digits-only node id; returns null on empty, non-digit, or int overflow.
    private static Integer parseNodeId(String rawId) {
        if (rawId == null || rawId.isEmpty()) {
            return null;
        }

        for (int i = 0; i < rawId.length(); i++) {
            char c = rawId.charAt(i);
            if (c < '0' || c > '9') {
                return null;
            }
        }

        try {
            return Integer.parseInt(rawId);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private void showContextMenu(MouseEvent e, int nodeId) {
        buildContextMenu(nodeId).show(e.getComponent(), e.getX(), e.getY());
    }

    // Build move context menu for a node; package-private for GUI regression tests.
    JPopupMenu buildContextMenu(int nodeId) {
        JPopupMenu contextMenu = new JPopupMenu();

        JMenuItem addEditComment = new JMenuItem(I18n.tr("moves.addEditComment"));
        contextMenu.add(addEditComment);
        JMenuItem deleteComment = new JMenuItem(I18n.tr("moves.deleteComment"));
        contextMenu.add(deleteComment);

        JMenu moveAnnotation = new JMenu(I18n.tr("moves.moveAnnotation"));
        JMenuItem blunder = new JMenuItem(I18n.tr("moves.blunder"));
        JMenuItem mistake = new JMenuItem(I18n.tr("moves.mistake"));
        JMenuItem dubiousMove = new JMenuItem(I18n.tr("moves.dubiousMove"));
        JMenuItem interestingMove = new JMenuItem(I18n.tr("moves.interestingMove"));
        JMenuItem goodMove = new JMenuItem(I18n.tr("moves.goodMove"));
        JMenuItem brilliantMove = new JMenuItem(I18n.tr("moves.brilliantMove"));
        JMenuItem noMoveAnnotation = new JMenuItem(I18n.tr("moves.noMoveAnnotation"));
        moveAnnotation.add(blunder);
        moveAnnotation.add(mistake);
        moveAnnotation.add(dubiousMove);
        moveAnnotation.add(interestingMove);
        moveAnnotation.add(goodMove);
        moveAnnotation.add(brilliantMove);
        moveAnnotation.add(noMoveAnnotation);
        contextMenu.add(moveAnnotation);

        JMenu posAnnotation = new JMenu(I18n.tr("moves.positionAnnotation"));
        JMenuItem unclear = new JMenuItem(I18n.tr("moves.unclear"));
        JMenuItem drawish = new JMenuItem(I18n.tr("moves.equal"));
        JMenuItem slightAdvantageWhite = new JMenuItem(I18n.tr("moves.slightAdvantageWhite"));
        JMenuItem slightAdvantageBlack = new JMenuItem(I18n.tr("moves.slightAdvantageBlack"));
        JMenuItem advantageWhite = new JMenuItem(I18n.tr("moves.advantageWhite"));
        JMenuItem advantageBlack = new JMenuItem(I18n.tr("moves.advantageBlack"));
        JMenuItem noPosAnnotation = new JMenuItem(I18n.tr("moves.noPositionAnnotation"));
        posAnnotation.add(unclear);
        posAnnotation.add(drawish);
        posAnnotation.add(slightAdvantageWhite);
        posAnnotation.add(slightAdvantageBlack);
        posAnnotation.add(advantageWhite);
        posAnnotation.add(advantageBlack);
        posAnnotation.add(noPosAnnotation);
        contextMenu.add(posAnnotation);

        JMenuItem removeAnnotation = new JMenuItem(I18n.tr("moves.removeAnnotations"));
        contextMenu.add(removeAnnotation);
        contextMenu.addSeparator();
        JMenuItem removeBoardMarkings = new JMenuItem(I18n.tr("moves.removeBoardMarkings"));
        contextMenu.add(removeBoardMarkings);
        contextMenu.addSeparator();

        JMenuItem moveVariantUp = new JMenuItem(I18n.tr("moves.moveVariantUp"));
        JMenuItem moveVariantDown = new JMenuItem(I18n.tr("moves.moveVariantDown"));
        JMenuItem deleteVariant = new JMenuItem(I18n.tr("moves.deleteVariant"));
        JMenuItem deleteFromHere = new JMenuItem(I18n.tr("moves.deleteFromHere"));
        contextMenu.add(moveVariantUp);
        contextMenu.add(moveVariantDown);
        contextMenu.add(deleteVariant);
        contextMenu.add(deleteFromHere);
        contextMenu.addSeparator();

        JMenuItem deleteAllComments = new JMenuItem(I18n.tr("moves.deleteAllComments"));
        JMenuItem deleteAllAnnotations = new JMenuItem(I18n.tr("moves.deleteAllAnnotations"));
        JMenuItem deleteAllBoardMarkings = new JMenuItem(I18n.tr("moves.deleteAllBoardMarkings"));
        JMenuItem deleteAllVariants = new JMenuItem(I18n.tr("moves.deleteAllVariants"));
        contextMenu.add(deleteAllComments);
        contextMenu.add(deleteAllAnnotations);
        contextMenu.add(deleteAllBoardMarkings);
        contextMenu.add(deleteAllVariants);

        addEditComment.addActionListener(controller_UI.editComment(nodeId));
        deleteComment.addActionListener(controller_UI.deleteComment(nodeId));
        blunder.addActionListener(controller_UI.addMoveAnnotation(nodeId, CONSTANTS.NAG_BLUNDER));
        mistake.addActionListener(controller_UI.addMoveAnnotation(nodeId, CONSTANTS.NAG_MISTAKE));
        dubiousMove.addActionListener(controller_UI.addMoveAnnotation(nodeId, CONSTANTS.NAG_DUBIOUS_MOVE));
        interestingMove.addActionListener(controller_UI.addMoveAnnotation(nodeId, CONSTANTS.NAG_SPECULATIVE_MOVE));
        goodMove.addActionListener(controller_UI.addMoveAnnotation(nodeId, CONSTANTS.NAG_GOOD_MOVE));
        brilliantMove.addActionListener(controller_UI.addMoveAnnotation(nodeId, CONSTANTS.NAG_BRILLIANT_MOVE));
        noMoveAnnotation.addActionListener(controller_UI.removeMoveAnnotations(nodeId));

        unclear.addActionListener(controller_UI.addPosAnnotation(nodeId, CONSTANTS.NAG_UNCLEAR_POSITION));
        drawish.addActionListener(controller_UI.addPosAnnotation(nodeId, CONSTANTS.NAG_DRAWISH_POSITION));
        slightAdvantageWhite.addActionListener(controller_UI.addPosAnnotation(nodeId, CONSTANTS.NAG_WHITE_SLIGHT_ADVANTAGE));
        slightAdvantageBlack.addActionListener(controller_UI.addPosAnnotation(nodeId, CONSTANTS.NAG_BLACK_SLIGHT_ADVANTAGE));
        advantageWhite.addActionListener(controller_UI.addPosAnnotation(nodeId, CONSTANTS.NAG_WHITE_DECISIVE_ADVANTAGE));
        advantageBlack.addActionListener(controller_UI.addPosAnnotation(nodeId, CONSTANTS.NAG_BLACK_DECISIVE_ADVANTAGE));
        noPosAnnotation.addActionListener(controller_UI.removePosAnnotations(nodeId));
        removeAnnotation.addActionListener(controller_UI.removeMoveAndPosAnnotations(nodeId));
        removeBoardMarkings.addActionListener(controller_UI.removeBoardMarkings(nodeId));

        moveVariantUp.addActionListener(controller_UI.moveVariantUp(nodeId));
        moveVariantDown.addActionListener(controller_UI.moveVariantDown(nodeId));
        deleteVariant.addActionListener(controller_UI.deleteVariant(nodeId));
        deleteFromHere.addActionListener(controller_UI.deleteFromHere(nodeId));

        deleteAllComments.addActionListener(controller_UI.deleteAllComments());
        deleteAllAnnotations.addActionListener(controller_UI.deleteAllAnnotations());
        deleteAllBoardMarkings.addActionListener(controller_UI.deleteAllBoardMarkings());
        deleteAllVariants.addActionListener(controller_UI.deleteAllVariants());

        return contextMenu;
    }


    public void updateFontSize(int fontSize) {
        if (fontSize <= 0) {
            return;
        }

        Font uiFont = UIManager.getFont("EditorPane.font");
        if (uiFont == null) {
            uiFont = UIManager.getFont("Label.font");
        }
        if (uiFont == null) {
            uiFont = getFont();
        }
        Font newFont = uiFont.deriveFont((float) fontSize);
        setFont(newFont);

        revalidate();
        repaint();
    }

    public void resetFontSize() {
        Font uiFont = UIManager.getFont("EditorPane.font");
        if (uiFont == null) {
            uiFont = UIManager.getFont("Label.font");
        }
        if (uiFont != null) {
            setFont(uiFont);
        }

        revalidate();
        repaint();
    }

    @Override
    public void updateUI() {
        super.updateUI();
        putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
        if (model != null && model.isUseCustomFontSizeMoveView()) {
            updateFontSize(model.getFontSizeMoveView());
        }
    }

    // Detach model and session listeners when the owning tab closes.
    void dispose() {
        if (model != null) {
            model.removeListener(this);
        }
        if (gameSession != null) {
            gameSession.removePropertyChangeListener(this);
        }
    }

    @Override
    public void propertyChange(PropertyChangeEvent evt) {

        if(evt.getPropertyName().equals("setFontSizeMoveView")) {
            System.out.println("move view: got property change set font size");
            updateFontSize(model.getFontSizeMoveView());
        }
        if(evt.getPropertyName().equals("resetFontSizeMoveView")) {
            resetFontSize();
        }
    }


}
