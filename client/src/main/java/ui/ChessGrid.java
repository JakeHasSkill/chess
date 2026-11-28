package ui;

import chess.ChessGame;
import chess.ChessPiece;
import chess.ChessPiece.PieceType;

import java.util.ArrayList;
import java.util.Map;

import static ui.EscapeSequences.*;

public class ChessGrid implements Grid {
    private final ChessTile[][] tiles;
    private int selectedRow, selectedColumn;
    private final ChessGame.TeamColor color;
    private final Screen previous, current;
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

    public ChessGrid(ChessPiece[][] board, ChessGame.TeamColor color, Screen previousScreen, Screen currentScreen) {
        this.color = color;
        ArrayList<ArrayList<ChessTile>> tilesBuilder = new ArrayList<>();
        if (color == ChessGame.TeamColor.WHITE) {
            addTilesLoopWhite(tilesBuilder, board);
        } else {
            addTilesLoopBlack(tilesBuilder, board);
        }
        this.tiles = tilesBuilder.stream().map(row -> row.toArray(new ChessTile[0])).toArray(ChessTile[][]::new);
        selectedRow = 0;
        selectedColumn = 0;
        previous = previousScreen;
        current = currentScreen;
    }

    private static void addTilesLoopWhite(ArrayList<ArrayList<ChessTile>> tilesBuilder, ChessPiece[][] board) {
        for (int row = 0; row <= 7; row++) {
            ArrayList<ChessTile> currentRow = new ArrayList<>();
            for (int col = 7; col >= 0; col--) {
                addTile(board, col, row, currentRow);
            }
            tilesBuilder.add(currentRow);
        }
    }

    private static void addTilesLoopBlack(ArrayList<ArrayList<ChessTile>> tilesBuilder, ChessPiece[][] board) {
        for (int row = 7; row >= 0; row--) {
            ArrayList<ChessTile> currentRow = new ArrayList<>();
            for (int col = 0; col <= 7; col++) {
                addTile(board, col, row, currentRow);
            }
            tilesBuilder.add(currentRow);
        }
    }

    private static void addTile(ChessPiece[][] board, int col, int row, ArrayList<ChessTile> currentRow) {
        boolean whiteTile = (col + row) % 2 == 1;
        ChessPiece piece = board[row][col];
        if (piece == null) {
            currentRow.add(new ChessTile("  ", whiteTile));
        } else if (piece.getTeamColor() == ChessGame.TeamColor.BLACK) {
            currentRow.add(new ChessTile(BLACK_PIECES.get(piece.getPieceType()), whiteTile));
        } else {
            currentRow.add(new ChessTile(WHITE_PIECES.get(piece.getPieceType()), whiteTile));
        }
    }

    private void goUp() {
        if (selectedRow == 0) {return;}
        selectedRow--;
    }

    private void goDown() {
        if (selectedRow == tiles[0].length - 1) {return;}
        selectedRow++;
    }

    private void goLeft() {
        if (selectedColumn == 0) {return;}
        selectedColumn--;
    }

    private void goRight() {
        if (selectedColumn == tiles.length - 1) {return;}
        selectedColumn++;
    }

    public Screen sendKeyPress(CLIKeyListener.KeyPress keyPress) {
        if (keyPress.key() == CLIKeyListener.Key.ESCAPE) {return previous;}
        else if (keyPress.key() == CLIKeyListener.Key.UP) {goUp();}
        else if (keyPress.key() == CLIKeyListener.Key.DOWN) {goDown();}
        else if (keyPress.key() == CLIKeyListener.Key.LEFT) {goLeft();}
        else if (keyPress.key() == CLIKeyListener.Key.RIGHT) {goRight();}
        return current;
    }

    public void backspace() {

    }

    public void sendLetter(char c) {

    }

    public String getValue(int row, int col) {
        return tiles[col][row].toString();
    }

    public int getSelectedRow() {return selectedRow;}
    public int getSelectedColumn() {return selectedColumn;}

    @Override
    public String toString() {
        StringBuilder output = new StringBuilder();
        if (color == ChessGame.TeamColor.WHITE) {
            output.append(SET_TEXT_COLOR_LIGHT_GREY + "  ａｂｃｄｅｆｇｈ  \r\n" + RESET_ALL_FORMATTING);
            for (int row = 0; row <= 7; row++) {
                output.append(SET_TEXT_COLOR_LIGHT_GREY).append(8 - row).append(" ").append(RESET_ALL_FORMATTING);
                for (int col = 0; col <= 7; col++) {
                    if (row == selectedRow && col == selectedColumn) {
                        output.append(tiles[col][row].toStringHighlighted());
                    } else {
                        output.append(tiles[col][row]);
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
                        output.append(tiles[col][row].toStringHighlighted());
                    } else {
                        output.append(tiles[col][row]);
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
