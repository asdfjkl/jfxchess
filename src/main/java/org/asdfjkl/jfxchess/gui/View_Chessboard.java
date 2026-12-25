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

import javax.swing.*;
import java.awt.*;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.util.ArrayList;

import org.asdfjkl.jfxchess.lib.Arrow;
import org.asdfjkl.jfxchess.lib.Board;
import org.asdfjkl.jfxchess.lib.BoardMarkupColor;
import org.asdfjkl.jfxchess.lib.ColoredField;
import org.asdfjkl.jfxchess.lib.Move;

import static java.awt.event.MouseEvent.*;
import static org.asdfjkl.jfxchess.lib.CONSTANTS.*;

public class View_Chessboard extends JPanel
        implements PropertyChangeListener {

    private final Model_JFXChess model;
    private final GameSession gameSession;
    private final Controller_UI controller_UI;
    private final Controller_Board controller_Board;

    final double outputScaleX = HighDPIHelper.getUIScaleFactor();

    int innerXOffset;
    int innerYOffset;
    int squareSize;

    final PieceImageProvider pieceImageProvider = new PieceImageProvider();

    Point moveSource;
    final GrabbedPiece grabbedPiece = new GrabbedPiece();
    boolean drawGrabbedPiece = false;

    Point colorClickSource;

    Arrow grabbedArrow;
    boolean drawGrabbedArrow = false;

    // Preserves existing green arrow and red square definitions, adding matching blue & yellow.
    private static final Color FIELD_GREEN = new Color(50, 140, 0, 102);
    private static final Color FIELD_RED = new Color(200, 0, 0, 102);
    private static final Color FIELD_YELLOW = new Color(225, 165, 0, 110);
    private static final Color FIELD_BLUE = new Color(0, 90, 200, 102);

    private static final Color ARROW_GREEN = new Color(50, 88, 0, 255);
    private static final Color ARROW_RED = new Color(185, 25, 25, 255);
    private static final Color ARROW_YELLOW = new Color(200, 150, 0, 255);
    private static final Color ARROW_BLUE = new Color(20, 75, 175, 255);

    private static final Color GRAB_GREEN = new Color(70, 130, 0, 255);
    private static final Color GRAB_RED = new Color(215, 50, 50, 255);
    private static final Color GRAB_YELLOW = new Color(230, 180, 0, 255);
    private static final Color GRAB_BLUE = new Color(45, 110, 215, 255);

    Color lastMoveColor;
    boolean backgroundNeedsRefresh = true;

    // Keeps split panes from shrinking the board to nothing.
    private static final int MIN_SIZE_BASE = 200;
    private static final String UCI_NULL_MOVE = "0000";
    private static final double MIN_ARROW_LENGTH = 1e-6;

    private BufferedImage bufferedBackground;

    public View_Chessboard(Model_JFXChess model,
                           GameSession gameSession,
                           Controller_UI controller_UI,
                           Controller_Board controller_Board) {

        setPreferredSize(new Dimension(500, 500));
        setMinimumSize(new Dimension(HighDPIHelper.scaleUI(MIN_SIZE_BASE), HighDPIHelper.scaleUI(MIN_SIZE_BASE)));

        this.model = model;
        this.gameSession = gameSession;
        this.model.addListener(this);
        this.gameSession.addPropertyChangeListener(this);
        this.controller_UI = controller_UI;
        this.controller_Board = controller_Board;

        grabbedPiece.setPiece(-1);
        moveSource = new Point(-1,-1);
        colorClickSource = new Point(-1,-1);
        grabbedArrow = new Arrow();
        grabbedArrow.xFrom = grabbedArrow.yFrom = grabbedArrow.xTo = grabbedArrow.yTo = -1;
        lastMoveColor = new Color(200,200,0,102);
        moveSource = new Point(-1,-1);

        addMouseListener(new MouseAdapter() {
            public void mousePressed(MouseEvent me) {
                handleMousePress(me);
                repaint();
            }
        });

        addMouseListener(new MouseAdapter() {
            public void mouseReleased(MouseEvent me) {
                handleMouseReleased(me);
                repaint();
            }
        });

        addMouseMotionListener(new MouseAdapter() {
            public void mouseDragged(MouseEvent me) {
                handleMouseDragged(me);
                repaint();
            }
        });

        addComponentListener(new ComponentAdapter() {
            public void componentResized(ComponentEvent componentEvent) {
                backgroundNeedsRefresh = true;
                revalidate();
                repaint();
            }
        });
    }

    public void refreshBackground() {

        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) {
            squareSize = 0;
            backgroundNeedsRefresh = true;
            return;
        }

        if (bufferedBackground != null && !backgroundNeedsRefresh
                && squareSize > 0
                && bufferedBackground.getWidth() == width
                && bufferedBackground.getHeight() == height) {
            return;
        }

        // size of real board incl. corner
        double minWidthHeight = Math.min(height, width);

        // spare 2 percent left and right
        int outerMargin = (int) (minWidthHeight * 0.05);
        int boardSize = (int) (minWidthHeight - (2 * outerMargin));

        int xOffset = outerMargin;
        if (width > height) {
            int surplus = width - height;
            xOffset += surplus / 2;
        }

        int borderMargin = 18; // (int) (minWidthHeight * 0.03);
        int computedSquareSize = ((boardSize - (2 * borderMargin)) / 8);
        if (computedSquareSize <= 0) {
            squareSize = 0;
            backgroundNeedsRefresh = true;
            return;
        }
        squareSize = computedSquareSize;
        innerXOffset = (xOffset + borderMargin);
        innerYOffset = (outerMargin + borderMargin);

        bufferedBackground = new BufferedImage(width, height,
                BufferedImage.TYPE_INT_ARGB);

        Graphics2D g2 = bufferedBackground.createGraphics();

        // fill background
        g2.setColor(model.getBoardStyle().getDarkSquareColor());
        g2.fillRect(0, 0, width, height);

        // paint board inc. margin with letters & numbers
        g2.setColor(model.getBoardStyle().getBorderColor());
        g2.fillRect(xOffset, outerMargin, (squareSize*8)+(borderMargin*2), (squareSize*8)+(borderMargin*2));

        // get the from and to field of the last move
        // to highlight those squares
        Point lastMoveFrom = null;
        Point lastMoveTo = null;
        Move move = gameSession.getGame().getCurrentNode().getMove();
        if (move != null && !UCI_NULL_MOVE.equals(move.getUci())) {
            int source = move.getMoveSourceSquare();
            int target = move.getMoveTargetSquare();
            if (isValidMailboxSquare(source) && isValidMailboxSquare(target)) {
                lastMoveFrom = Board.internalToXY(source);
                lastMoveTo = Board.internalToXY(target);
            }
        }

        // paint squares
        Color fieldColor;
        for(int i=0;i<8;i++) {
            for(int j=0;j<8;j++) {
                if((j%2 == 0 && i%2==1) || (j%2 == 1 && i%2==0)) {
                    if(!gameSession.getFlipBoard()) {
                        fieldColor = model.getBoardStyle().getLightSquareColor();
                    } else {
                        fieldColor = model.getBoardStyle().getDarkSquareColor();
                    }
                } else {
                    if(!gameSession.getFlipBoard()) {
                        fieldColor = model.getBoardStyle().getDarkSquareColor();
                    } else {
                        fieldColor = model.getBoardStyle().getLightSquareColor();
                    }
                }
                int x = (innerXOffset) + (i*squareSize);
                if(gameSession.getFlipBoard()) {
                    x = innerXOffset+((7-i)*squareSize);
                }
                int y = (innerYOffset) + ((7-j)*squareSize);

                g2.setColor(fieldColor);
                g2.fillRect(x,y,squareSize,squareSize);

                if(lastMoveFrom != null && lastMoveTo != null) {
                    boolean markField = false;
                    if(!gameSession.getFlipBoard()) {
                        if ((lastMoveFrom.getX() == i && lastMoveFrom.getY() == j) ||
                                (lastMoveTo.getX() == i && lastMoveTo.getY() == j)) {
                            markField = true;
                        }
                    }
                    if(gameSession.getFlipBoard()) {
                        if ((lastMoveFrom.getX() == i && lastMoveFrom.getY() == 7 - j) ||
                                (lastMoveTo.getX() == i && lastMoveTo.getY() == 7 - j)) {
                            markField = true;
                        }
                    }
                    if(markField) {
                        g2.setColor(lastMoveColor);
                        g2.fillRect(x, y, squareSize, squareSize);
                    }
                }
            }
        }



        // draw the board coordinates
        g2.setColor(model.getBoardStyle().getCoordinateColor());
        for(int i=0;i<8;i++) {
            if(gameSession.getFlipBoard()){
                char ch = (char) (65 + (7 - i));
                String idx = Character.toString(ch);
                String num = Integer.toString(i + 1);
                g2.drawString(idx, innerXOffset + (i * squareSize) + (squareSize / 2) - 4,
                        (int) (innerYOffset + (8 * squareSize) + (borderMargin * 0.8)));
                g2.drawString(num, xOffset + 5, innerYOffset + (i * squareSize) + (squareSize / 2) + 4);
            } else{
                char ch = (char) (65 + i);
                String idx = Character.toString(ch);
                String num = Integer.toString(8 - i);
                g2.drawString(idx, innerXOffset + (i * squareSize) + (squareSize / 2) - 4,
                        (int) (innerYOffset + (8 * squareSize) + (borderMargin * 0.8)));
                g2.drawString(num, xOffset + 5, innerYOffset + (i * squareSize) + (squareSize / 2) + 4);
            }
        }

        // draw pieces
        Board b = gameSession.getGame().getCurrentNode().getBoard();
        for(int i=0;i<8;i++) {
            for (int j = 0; j < 8; j++) {
                int x;
                if(gameSession.getFlipBoard()) {
                    x = innerXOffset+((7-i)*squareSize);
                } else {
                    x = innerXOffset+(i*squareSize);
                }
                // drawing coordinates are from top left
                // whereas chess coords are from bottom left
                int y = innerYOffset+((7-j)*squareSize);
                int piece = 0;
                if(gameSession.getFlipBoard()) {
                    piece = b.getPieceAt(i, 7-j);
                } else {
                    piece = b.getPieceAt(i, j);
                }
                if(piece != EMPTY && piece != FRINGE) {
                    if(!gameSession.getFlipBoard()) {
                        if (!(drawGrabbedPiece && i == moveSource.x && j == moveSource.y)) {
                            Image pieceImage = pieceImageProvider.getImage(piece, (int) (squareSize * this.outputScaleX),
                                    model.getBoardStyle().getPieceStyle());
                            g2.drawImage(pieceImage, x, y, squareSize, squareSize, null);
                        }
                    } else {
                        if (!(drawGrabbedPiece && i == moveSource.x && (7-j) == moveSource.y)) {
                            Image pieceImage = pieceImageProvider.getImage(piece, (int) (squareSize * this.outputScaleX),
                                    model.getBoardStyle().getPieceStyle());
                            g2.drawImage(pieceImage, x, y, squareSize, squareSize, null);
                        }
                    }
                }
            }
        }

        // mark side to move
        int x_side_to_move = innerXOffset + 8 * squareSize + 6;
        int y_side_to_move = innerYOffset + 8 * squareSize + 6;
        if(b.turn == WHITE) {
            if(gameSession.getFlipBoard()) {
                y_side_to_move = innerYOffset - 11;
            }
        }
        if(b.turn == BLACK) {
            if(!gameSession.getFlipBoard()) {
                y_side_to_move = innerYOffset - 11;
            }
        }
        g2.setColor(model.getBoardStyle().getLightSquareColor());
        g2.fillRect(x_side_to_move, y_side_to_move, 4,4);
        // }

        g2.dispose();

        backgroundNeedsRefresh = false;
    }

    // Valid 10x12 mailbox squares span A1 (21) through H8 (98) with files 1..8.
    private static boolean isValidMailboxSquare(int sq) {
        if (sq < A1 || sq > H8) {
            return false;
        }
        int col = sq % 10;
        return col >= 1 && col <= 8;
    }

    @Override
    public void paintComponent(Graphics g) {

        super.paintComponent(g);

        // Paint on a child copy so Swing's caller Graphics is never disposed.
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            refreshBackground();
            if (bufferedBackground == null || squareSize <= 0) {
                return;
            }
            g2.drawImage(bufferedBackground, 0, 0, null);

            // paint colored fields
            for(ColoredField coloredField : gameSession.getGame().getCurrentNode().getColoredFields()) {

                int i = coloredField.x;
                int j = coloredField.y;

                int x = (innerXOffset) + (i*squareSize);
                int y = (innerYOffset) + ((7-j)*squareSize);
                if(gameSession.getFlipBoard()) {
                    x = innerXOffset+((7-i)*squareSize);
                    y = (innerYOffset) + (j*squareSize);
                }

                g2.setColor(fieldColor(coloredField.color));
                g2.fillRect(x,y,squareSize,squareSize);
            }

            // draw grabbed piece
            if(drawGrabbedPiece) {
                int offset = squareSize / 2;
                Image pieceImage = pieceImageProvider.getImage(grabbedPiece.getPiece(),
                        (int) (squareSize * this.outputScaleX), model.getBoardStyle().getPieceStyle());
                g2.drawImage(pieceImage, (int) (grabbedPiece.getCurrentXLocation() - offset),
                        (int) (grabbedPiece.getCurrentYLocation() - offset), squareSize, squareSize, null);
            }

            // draw arrows
            ArrayList<Arrow> arrows = gameSession.getGame().getCurrentNode().getArrows();
            if(arrows != null) {
                for (Arrow ai : gameSession.getGame().getCurrentNode().getArrows()) {
                    drawArrow(g2, ai, arrowColor(ai.color), innerXOffset, innerYOffset);
                }
            }

            // draw currently grabbed arrow
            if(drawGrabbedArrow
                    && grabbedArrow.xFrom != -1 && grabbedArrow.yFrom != -1
                    && grabbedArrow.xTo != -1 && grabbedArrow.yTo != -1
                    && ((grabbedArrow.xFrom != grabbedArrow.xTo) || (grabbedArrow.yFrom != grabbedArrow.yTo))) {
                drawArrow(g2, grabbedArrow, grabArrowColor(grabbedArrow.color), innerXOffset, innerYOffset);
            }
        } finally {
            g2.dispose();
        }
    }

    private void drawArrow(Graphics2D g2, Arrow arrow, Color color, int boardOffsetX, int boardOffsetY) {

        int xFrom = 0;
        int xTo = 0;
        int yFrom = 0;
        int yTo = 0;
        if(gameSession.getFlipBoard()) {
            xFrom = boardOffsetX+((7-arrow.xFrom)*squareSize) + (squareSize/2);
            xTo = boardOffsetX+((7-arrow.xTo)*squareSize) + (squareSize/2);
            yFrom = boardOffsetY+(arrow.yFrom*squareSize)+ (squareSize/2);
            yTo = boardOffsetY+(arrow.yTo*squareSize)+ (squareSize/2);
        } else {
            xFrom = boardOffsetX+(arrow.xFrom*squareSize)+ (squareSize/2);
            xTo = boardOffsetX+(arrow.xTo*squareSize)+ (squareSize/2);
            yFrom = boardOffsetY+((7-arrow.yFrom)*squareSize)+ (squareSize/2);
            yTo = boardOffsetY+((7-arrow.yTo)*squareSize)+ (squareSize/2);
        }

        // incredible annoying calculation to get arrow head
        Point fromPoint = new Point(xFrom, yFrom);
        Point toPoint = new Point(xTo, yTo);

        // added to toPoint to place arrow head
        // somewhere in the center
        double vx = -toPoint.getX() + fromPoint.getX();
        double vy = -toPoint.getY() + fromPoint.getY();

        // vectors correspond to the arrows
        double dx = toPoint.getX() - fromPoint.getX();
        double dy = toPoint.getY() - fromPoint.getY();

        double length = Math.sqrt(dx * dx + dy * dy);
        if (length < MIN_ARROW_LENGTH) {
            return;
        }

        double unitDx = dx / length;
        double unitDy = dy / length;

        // adjusted according to arrow length
        vx = vx * ((double) squareSize /6 /length);
        vy = vy * ((double) squareSize /6 /length);

        toPoint = new Point((int) (toPoint.getX() - vx), (int) (toPoint.getY() - vy));

        int arrowHeadBoxSize = squareSize/4;
        Point arrowPoint1 = new Point(
                (int) (toPoint.getX() - unitDx * arrowHeadBoxSize - unitDy * arrowHeadBoxSize),
                (int) (toPoint.getY() - unitDy * arrowHeadBoxSize + unitDx * arrowHeadBoxSize));

        Point arrowPoint2 = new Point(
                (int) (toPoint.getX() - unitDx * arrowHeadBoxSize + unitDy * arrowHeadBoxSize),
                (int) (toPoint.getY() - unitDy * arrowHeadBoxSize - unitDx * arrowHeadBoxSize));

        g2.setColor(color);
        g2.fillPolygon( new int[] { toPoint.x, arrowPoint1.x, arrowPoint2.x },
                new int[] { toPoint.y, arrowPoint1.y, arrowPoint2.y },
                3);

        // take the old center coordinates to draw the
        // line to, so that the line does not
        // cover the arrow head due to the line's thickness
        Point to = new Point(xTo, yTo);
        g2.setStroke(new BasicStroke(squareSize/6));
        g2.drawLine(fromPoint.x, fromPoint.y, to.x, to.y);
    }

    Point getBoardPosition(double x, double y) {

        if(x > innerXOffset && y > innerYOffset
                && x < (innerXOffset + 8*squareSize)
                && y < (innerYOffset + 8*squareSize)) {

            int i = (int) x - innerXOffset;
            int j = (int) y - innerYOffset;

            if(gameSession.getFlipBoard()) {
                i = 7 - (i / squareSize);
                j = j / squareSize;
            } else {
                i = i / squareSize;
                j = 7 - (j / squareSize);
            }
            return new Point(i,j);
        }
        return null;
    }

    void touchPiece(int boardX, int boardY, double currentXLocation, double currentYLocation) {

        moveSource = new Point();
        moveSource.x = boardX;
        moveSource.y = boardY;

        grabbedPiece.setCurrentXLocation(currentXLocation);
        grabbedPiece.setCurrentYLocation(currentYLocation);
        grabbedPiece.setPiece(gameSession.getGame().getCurrentNode().getBoard()
                .getPieceAt(boardX, boardY));
        drawGrabbedPiece = true;
        backgroundNeedsRefresh = true;
    }


    private void handleMousePress(MouseEvent e) {

        if(!gameSession.isBlockGui()) {
            int mouseButton = e.getButton();
            if (mouseButton == BUTTON1) {
                Board b = gameSession.getGame().getCurrentNode().getBoard();
                Point boardPos = getBoardPosition(e.getX(), e.getY());
                // case (a) 1) user clicks source field, then 2) clicks destination
                // case (b) user clicks and drags piece
                if (boardPos != null) {
                    if (grabbedPiece.getPiece() != -1) {
                        // case a) 2)
                        Move m = new Move(moveSource.x, moveSource.y, boardPos.x, boardPos.y);
                        if (b.isLegalAndPromotes(m)) {
                            model.setShortcutsEnabled(false);
                            DialogPromotion dlgProm = new DialogPromotion(
                                    dialogOwner(),
                                    I18n.tr("dialog.promotion.title"),
                                    b.turn,
                                    model.getBoardStyle().getPieceStyle()
                            );
                            dlgProm.setVisible(true);
                            model.setShortcutsEnabled(true);
                            int promotionPiece = dlgProm.getSelectedPiece();
                            if (promotionPiece != EMPTY) {
                                m.setPromotionPiece(promotionPiece);
                                controller_Board.applyMove(m);
                            }
                            resetMove();
                        } else if (b.isLegal(m)) {
                            controller_Board.applyMove(m);
                            resetMove();
                        } else {
                            resetMove();
                            if (b.isPieceAt(boardPos.x, boardPos.y)) {
                                touchPiece(boardPos.x, boardPos.y, e.getX(), e.getY());
                            }
                        }
                    } else { // case a) 1) or b)
                        if (b.isPieceAt(boardPos.x, boardPos.y)) {
                            touchPiece(boardPos.x, boardPos.y, e.getX(), e.getY());
                        }
                    }
                }
            }
            if (mouseButton == BUTTON3) {
                Point boardCoordinate = getBoardPosition(e.getX(), e.getY());
                handleRightClick(boardCoordinate, markupColor(e));
            }
        }
        backgroundNeedsRefresh = true;
    }



    private void handleMouseDragged(MouseEvent me) {
        if (gameSession.isBlockGui()) {
            boolean hadGrab = drawGrabbedPiece || drawGrabbedArrow;
            drawGrabbedArrow = false;
            resetMove();
            if (hadGrab) {
                backgroundNeedsRefresh = true;
            }
            return;
        }

        if(drawGrabbedPiece && grabbedPiece.getPiece() != -1) {
            grabbedPiece.setCurrentXLocation(me.getX());
            grabbedPiece.setCurrentYLocation(me.getY());
            repaint();
        }
        if(drawGrabbedArrow) {
            Point xy = getBoardPosition(me.getX(), me.getY());
            if(xy != null) {
                grabbedArrow.xTo = xy.x;
                grabbedArrow.yTo = xy.y;
                grabbedArrow.color = markupColor(me);
                repaint();
            }
        }
    }

    private void handleMouseReleased(MouseEvent me) {
        if (gameSession.isBlockGui()) {
            boolean hadGrab = drawGrabbedPiece || drawGrabbedArrow;
            drawGrabbedArrow = false;
            resetMove();
            if (hadGrab) {
                backgroundNeedsRefresh = true;
            }
            return;
        }

        int mouseButton = me.getButton();
        if(mouseButton == BUTTON1) {
            drawGrabbedPiece = false;
            Point boardPos = getBoardPosition(me.getX(), me.getY());
            if (boardPos == null) {
                resetMove();
            } else if (grabbedPiece.getPiece() != -1) {
                Board b = gameSession.getGame().getCurrentNode().getBoard();
                if (!(boardPos.x == moveSource.x && boardPos.y == moveSource.y)) {
                    Move m = new Move(moveSource.x, moveSource.y, boardPos.x, boardPos.y);
                    if (b.isLegalAndPromotes(m)) {
                        model.setShortcutsEnabled(false);
                        DialogPromotion dlgPromotion = new DialogPromotion(dialogOwner(),
                                I18n.tr("dialog.promotion.title"),
                                b.turn,
                                model.getBoardStyle().getPieceStyle()
                        );
                        dlgPromotion.setVisible(true);
                        model.setShortcutsEnabled(true);
                        if(dlgPromotion.getSelectedPiece() != EMPTY) {
                            m.setPromotionPiece(dlgPromotion.getSelectedPiece());
                            controller_Board.applyMove(m);
                        }
                        resetMove();
                    } else if (b.isLegal(m)) {
                        controller_Board.applyMove(m);
                        resetMove();
                    } else {
                        resetMove();
                    }

                }
            }
        }
        if(mouseButton == BUTTON3) {
            Point boardCoordinate = getBoardPosition(me.getX(), me.getY());
            handleRightClickRelease(boardCoordinate, markupColor(me));
        }
        backgroundNeedsRefresh = true;
        repaint();
    }

    private void handleRightClickRelease(Point boardCoordinate, BoardMarkupColor color) {
        if (!drawGrabbedArrow) {
            return;
        }
        drawGrabbedArrow = false;
        if (boardCoordinate == null) {
            return;
        }

        if (boardCoordinate.x != colorClickSource.x || boardCoordinate.y != colorClickSource.y) {
            Arrow a = new Arrow(colorClickSource.x, colorClickSource.y,
                    boardCoordinate.x, boardCoordinate.y, color);
            controller_Board.addOrRemoveArrow(a);
        } else {
            ColoredField c = new ColoredField(boardCoordinate.x, boardCoordinate.y, color);
            controller_Board.addOrRemoveColoredField(c);
        }
    }

    private void handleRightClick(Point boardCoordinate, BoardMarkupColor color) {
        if (boardCoordinate == null) {
            return;
        }
        colorClickSource.x = boardCoordinate.x;
        colorClickSource.y = boardCoordinate.y;

        grabbedArrow.xFrom = boardCoordinate.x;
        grabbedArrow.yFrom = boardCoordinate.y;
        grabbedArrow.xTo = boardCoordinate.x;
        grabbedArrow.yTo = boardCoordinate.y;
        grabbedArrow.color = color;
        drawGrabbedArrow = true;
    }

    // Lichess-style modifier mapping: Right=Green, Shift=Red, Alt=Blue, Ctrl or Shift+Alt=Yellow.
    private BoardMarkupColor markupColor(MouseEvent e) {
        boolean shift = e.isShiftDown();
        boolean alt = e.isAltDown();
        boolean ctrl = e.isControlDown();
        if (ctrl || (shift && alt)) {
            return BoardMarkupColor.YELLOW;
        }
        if (shift) {
            return BoardMarkupColor.RED;
        }
        if (alt) {
            return BoardMarkupColor.BLUE;
        }
        return BoardMarkupColor.GREEN;
    }

    private Color fieldColor(BoardMarkupColor color) {
        if (color == null) {
            return FIELD_GREEN;
        }
        return switch (color) {
            case GREEN -> FIELD_GREEN;
            case RED -> FIELD_RED;
            case YELLOW -> FIELD_YELLOW;
            case BLUE -> FIELD_BLUE;
        };
    }

    private Color arrowColor(BoardMarkupColor color) {
        if (color == null) {
            return ARROW_GREEN;
        }
        return switch (color) {
            case GREEN -> ARROW_GREEN;
            case RED -> ARROW_RED;
            case YELLOW -> ARROW_YELLOW;
            case BLUE -> ARROW_BLUE;
        };
    }

    private Color grabArrowColor(BoardMarkupColor color) {
        if (color == null) {
            return GRAB_GREEN;
        }
        return switch (color) {
            case GREEN -> GRAB_GREEN;
            case RED -> GRAB_RED;
            case YELLOW -> GRAB_YELLOW;
            case BLUE -> GRAB_BLUE;
        };
    }

    void resetMove() {

        moveSource.x = -1;
        moveSource.y = -1;
        grabbedPiece.setPiece(-1);
        drawGrabbedPiece = false;
    }

    private Frame dialogOwner() {
        Window window = SwingUtilities.getWindowAncestor(this);
        if (window instanceof Frame frame) {
            return frame;
        }
        return model.mainFrameRef;
    }

    // Detach model/session listeners and release the cached board image on tab close.
    void dispose() {
        if (model != null) {
            model.removeListener(this);
        }
        if (gameSession != null) {
            gameSession.removePropertyChangeListener(this);
        }
        if (bufferedBackground != null) {
            bufferedBackground.flush();
            bufferedBackground = null;
        }
        backgroundNeedsRefresh = true;
    }

    @Override
    public void propertyChange(PropertyChangeEvent evt) {
        if ("boardFlipped".equals(evt.getPropertyName())) {
            resetMove();
            backgroundNeedsRefresh = true;
            repaint();
        }
        if ("pieceStyle".equals(evt.getPropertyName()) ||
                "boardColor".equals(evt.getPropertyName())) {
            backgroundNeedsRefresh = true;
            repaint();
        }
        if ("currentGameNodeChanged".equals(evt.getPropertyName())) {
            resetMove();
            backgroundNeedsRefresh = true;
            repaint();
        }
        if ("gameChanged".equals(evt.getPropertyName())
                || "treeChanged".equals(evt.getPropertyName())) {
            resetMove();
            backgroundNeedsRefresh = true;
            repaint();
        }
    }
}
