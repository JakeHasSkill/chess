package ui;

import static ui.EscapeSequences.*;

public class Button extends Option{
    private final String text;
    private final Screen buttonDestination;
    private final int id;

    public Button(String text, Screen buttonDestination) {
        this.text = text;
        this.buttonDestination = buttonDestination;
        this.id = 0;
    }

    public Button(String text, MenuScreen buttonDestination, int id) {
        this.text = text;
        this.buttonDestination = buttonDestination;
        this.id = id;
    }

    public int getId() {
        return id;
    }

    @Override
    public String toString() {
        return text;
    }

    @Override
    public String toStringHighlighted() {
        return SET_TEXT_BOLD + text + RESET_ALL_FORMATTING;
    }

    public Screen getDestination() {
        return buttonDestination;
    }
}
