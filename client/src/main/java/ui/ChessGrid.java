package ui;

import chess.ChessGame;
import chess.ChessMove;
import chess.ChessPiece;
import chess.ChessPiece.PieceType;
import chess.ChessPosition;
import client.ClientLogic;

import java.util.ArrayList;
import java.util.Map;
import java.util.function.IntPredicate;
import java.util.function.Predicate;

import static ui.EscapeSequences.*;

public class ChessGrid implements Grid {
    private volatile ChessTile[][] tiles;
    private int selectedRow, selectedColumn;
    private ChessPosition pieceToMove;
    private final ChessGame.TeamColor color;
    private InGameScreen previous, current;
    private final ClientLogic clientLogic;
    private static final Map<PieceType, String> WHITE_PIECES = Map.of(
            PieceType.ROOK, WHITE_ROOK,
            PieceType.BISHOP, WHITE_BISHOP,
            PieceType.KNIGHT, WHITE_KNIGHT,
            PieceType.QUEEN, WHITE_QUEEN,
            PieceType.KING, WHITE_KING,
            PieceType.PAWN, WHITE_PAWN
    );
    private static final Map<PieceType, String> BLACK_PIECES = Map.of(
            PieceType.ROOK, BLACK_ROOK,
            PieceType.BISHOP, BLACK_BISHOP,
            PieceType.KNIGHT, BLACK_KNIGHT,
            PieceType.QUEEN, BLACK_QUEEN,
            PieceType.KING, BLACK_KING,
            PieceType.PAWN, BLACK_PAWN
    );

    public ChessGrid(ChessPiece[][] board, ChessGame.TeamColor color, InGameScreen previousScreen,
                     InGameScreen currentScreen, ClientLogic clientLogic) {
        this.color = color;
        selectedRow = 0;
        selectedColumn = 0;
        previous = previousScreen;
        current = currentScreen;
        this.clientLogic = clientLogic;
        updateGrid(board);
    }

    public void updateGrid(ChessPiece[][] board) {
        ArrayList<ArrayList<ChessTile>> tilesBuilder = new ArrayList<>();
        overwriteTilesLoop(board, tilesBuilder);
        this.tiles = tilesBuilder.stream().map(row -> row.toArray(new ChessTile[0])).toArray(ChessTile[][]::new);
    }

    private void overwriteTilesLoop(ChessPiece[][] board, ArrayList<ArrayList<ChessTile>> tilesBuilder) {
        int row, rowIncrement, col, colIncrement;
        int uiRow = 0; int uiCol = 0;
        IntPredicate finishedRow, finishedCol;
        if (color == ChessGame.TeamColor.WHITE) {
            row = 7; rowIncrement = -1;
            col = 0; colIncrement = 1;
            finishedRow = currentRow -> currentRow >= 0;
            finishedCol = currentCol -> currentCol <= 7;
        } else {
            row = 0; rowIncrement = 1;
            col = 7; colIncrement = -1;
            finishedRow = currentRow -> currentRow <= 7;
            finishedCol = currentCol -> currentCol >= 0;
        }
        for (; finishedRow.test(row); row += rowIncrement) {
            ArrayList<ChessTile> tilesRow = new ArrayList<>();
            for (; finishedCol.test(col); col += colIncrement) {
                boolean whiteTile = (col + row) % 2 == 1;
                ChessPiece piece = board[col][row];
                tilesRow.add(addTile(piece, whiteTile, uiRow, uiCol));
                uiCol += 1;
            }
            tilesBuilder.add(tilesRow);
            col += -8 * colIncrement;
            uiCol = 0;
            uiRow += 1;
        }
    }

    public void changeScreens(InGameScreen previous, InGameScreen current) {
        this.previous = previous;
        this.current = current;
    }

    public void selectPieceToMove() {
        pieceToMove = getPosition(selectedRow, selectedColumn);
    }

    public ChessPosition getMoveEnd() {
        return getPosition(selectedRow, selectedColumn);
    }

    public ChessPosition getMoveStart() {
        return pieceToMove;
    }

    private ChessPosition getPosition(int row, int col) {
        if (color == ChessGame.TeamColor.BLACK) {
            return new ChessPosition(row + 1, (7 - col) + 1);
        } else {
            return new ChessPosition((7 - row) + 1, col + 1);
        }
    }

    private ChessTile addTile(ChessPiece piece, boolean whiteTile, int row, int col) {
        InGameScreen destination = current;
        String text;
        boolean greenTile = false;
        if (current == InGameScreen.MOVE_SELECT || current == InGameScreen.MOVE_OBSERVE) {
            ChessPosition tilePosition = getPosition(row, col);
            if (clientLogic.getMoves(pieceToMove).contains(tilePosition)) {
                if (current == InGameScreen.MOVE_SELECT) {
                    destination = InGameScreen.MAKE_MOVE;
                } else {destination = current;}
                greenTile = true;
            }
        } else if (current == InGameScreen.PIECE_SELECT) {
            if (piece == null) {destination = current;}
            else {destination = InGameScreen.MOVE_SELECT;}
        }
        if (piece == null) {text = "  ";}
        else if (piece.getTeamColor() == ChessGame.TeamColor.BLACK) {
            text = BLACK_PIECES.get(piece.getPieceType());
        } else {text = WHITE_PIECES.get(piece.getPieceType());}
        return new ChessTile(text, whiteTile, destination, greenTile);
    }

    private void goUp() {
        if (selectedRow == 0) {return;}
        selectedRow--;
    }

    private void goDown() {
        if (selectedRow == 7) {return;}
        selectedRow++;
    }

    private void goLeft() {
        if (selectedColumn == 0) {return;}
        selectedColumn--;
    }

    private void goRight() {
        if (selectedColumn == 7) {return;}
        selectedColumn++;
    }

    public InGameScreen sendKeyPress(CLIKeyListener.KeyPress keyPress) {
        if (keyPress.key() == CLIKeyListener.Key.ESCAPE) {return previous;}
        else if (keyPress.key() == CLIKeyListener.Key.UP) {goUp();}
        else if (keyPress.key() == CLIKeyListener.Key.DOWN) {goDown();}
        else if (keyPress.key() == CLIKeyListener.Key.LEFT) {goLeft();}
        else if (keyPress.key() == CLIKeyListener.Key.RIGHT) {goRight();}
        else if (keyPress.key() == CLIKeyListener.Key.ENTER) {
            return tiles[selectedRow][selectedColumn].screen;
        }
        return current;
    }

    public void backspace() {

    }

    public void sendLetter(char c) {

    }

    public String getValue(int row, int col) {
        return tiles[row][col].toString();
    }

    public int getSelectedRow() {return selectedRow;}
    public int getSelectedColumn() {return selectedColumn;}

    @Override
    public String toString() {
        ChessTile[][] tiles = this.tiles;
        StringBuilder output = new StringBuilder();
        if (color == ChessGame.TeamColor.WHITE) {
            output.append(SET_TEXT_COLOR_LIGHT_GREY + "  ａｂｃｄｅｆｇｈ  \r\n" + RESET_ALL_FORMATTING);
            for (int row = 0; row <= 7; row++) {
                output.append(SET_TEXT_COLOR_LIGHT_GREY).append(8 - row).append(" ").append(RESET_ALL_FORMATTING);
                for (int col = 0; col <= 7; col++) {
                    if (row == selectedRow && col == selectedColumn) {
                        output.append(tiles[row][col].toStringHighlighted());
                    } else {
                        output.append(tiles[row][col]);
                    }
                }
                output.append(SET_TEXT_COLOR_LIGHT_GREY).append(" ").append(8 - row).append(RESET_ALL_FORMATTING);
                output.append("\r\n");
            }
            output.append(SET_TEXT_COLOR_LIGHT_GREY + "  ａｂｃｄｅｆｇｈ  \r\n" + RESET_ALL_FORMATTING);
        } else {
            output.append(SET_TEXT_COLOR_LIGHT_GREY + "  ｈｇｆｅｄｃｂａ  \r\n" + RESET_ALL_FORMATTING);
            for (int row = 0; row <= 7; row++) {
                output.append(SET_TEXT_COLOR_LIGHT_GREY).append(1 + row).append(" ").append(RESET_ALL_FORMATTING);
                for (int col = 0; col <= 7; col++) {
                    if (row == selectedRow && col == selectedColumn) {
                        output.append(tiles[row][col].toStringHighlighted());
                    } else {
                        output.append(tiles[row][col]);
                    }
                }
                output.append(SET_TEXT_COLOR_LIGHT_GREY).append(" ").append(1 + row).append(RESET_ALL_FORMATTING);
                output.append("\r\n");
            }
            output.append(SET_TEXT_COLOR_LIGHT_GREY + "  ｈｇｆｅｄｃｂａ  \r\n" + RESET_ALL_FORMATTING);
        }
        return output.toString().stripTrailing();
    }
}
