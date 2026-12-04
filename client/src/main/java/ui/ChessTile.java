package ui;

import static ui.EscapeSequences.*;

public class ChessTile extends Option {
    private final String text;
    private final boolean whiteTile, greenTile;
    public final InGameScreen screen;

    public ChessTile(String text, boolean whiteTile, InGameScreen screen, boolean greenTile) {
        this.text = text;
        this.whiteTile = whiteTile;
        this.screen = screen;
        this.greenTile = greenTile;
    }

    @Override
    public String toString() {
        StringBuilder output = new StringBuilder();
        if (greenTile) {
            if (whiteTile) {output.append(SET_BG_COLOR_GREEN);}
            else {output.append(SET_BG_COLOR_DARK_GREEN);}
        } else if (whiteTile) {
            output.append(SET_BG_COLOR_LIGHT_GREY);
        }
        output.append(text).append(RESET_ALL_FORMATTING);
        return output.toString();
    }

    @Override
    public String toStringHighlighted() {
        return SET_BG_COLOR_BLUE + text + RESET_ALL_FORMATTING;
    }
}
