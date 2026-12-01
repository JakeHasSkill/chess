package ui;

import java.io.IOException;
import java.util.ArrayList;
import java.util.stream.Stream;

import chess.*;
import client.ClientLogic;
import model.GameData;

import static ui.EscapeSequences.*;

public class CommandLineUI {
    private final ClientLogic clientLogic;
    private final CLIKeyListener cliKeyListener = new CLIKeyListener();
    private int terminalWidth, terminalHeight;
    private StringBuilder screenBufferCenter, screenBufferTop, screenBufferBottom;
    private StringBuilder previousBufferCenter, previousBufferTop, previousBufferBottom;
    private enum RowAlign {TOP, CENTER, BOTTOM}
    private Screen currentScreen;
    private GameData gameToJoin;
    private ChessGrid currentChessGrid;

    public CommandLineUI(ClientLogic clientLogic) {
        this.clientLogic = clientLogic;
    }

    public void startUI() {
        new Thread(this::startUiThread).start();
    }

    private void startUiThread() {
        this.currentScreen = Screen.PRE_LOGIN;
        try {
            runBashCommand("stty raw -echo < /dev/tty");
        }
        catch (IOException | InterruptedException e) {
            System.err.println("Failed to switch terminal to raw mode");
            return;
        }
        Runtime.getRuntime().addShutdownHook(new Thread(CommandLineUI::revertTerminal));
        screenBufferCenter = new StringBuilder();
        screenBufferTop = new StringBuilder();
        screenBufferBottom = new StringBuilder();

        setDimensions();

        System.out.print(moveCursor(1, 1)); // this can be taken out later
        System.out.print(ENTER_ALT_SCREEN + ERASE_SCREEN + HIDE_CURSOR + "Chess UI :)");
        System.out.flush();

        ui: while (true) {
            switch (currentScreen) {
                case PRE_LOGIN -> currentScreen = preLoginLoop();
                case REGISTER -> currentScreen = registerLoop();
                case LOGIN -> currentScreen = loginLoop();
                case LIST_GAMES -> currentScreen = listGamesLoop();
                case CREATE_GAME -> currentScreen = createGameLoop();
                case JOIN_GAME -> currentScreen = joinGameLoop();
                case IN_GAME -> currentScreen = inGameLoop();
                case IN_GAME_OBSERVE -> currentScreen = observeGameLoop();
                case QUIT -> {break ui;}
            }
        }

        revertTerminal();
    }

    private void setDimensions() {
        try {
            String result = runBashCommand("stty size < /dev/tty").trim();
            String[] results = result.split("\\s+");
            terminalHeight = Integer.parseInt(results[0]);
            terminalWidth = Integer.parseInt(results[1]);
        } catch (IOException | InterruptedException e) {
            System.err.println("Error setting terminal dimensions");
        }
    }

    public void updateCurrentChessGrid() {
        currentChessGrid.updateGrid(clientLogic.getCurrentGame().game().getBoard().getBoard());
        drawMenu(currentChessGrid);
    }

    private Screen observeGameLoop() {
        ChessGrid chessGrid = new ChessGrid(
                clientLogic.getCurrentGame().game().getBoard().getBoard(), ChessGame.TeamColor.WHITE,
                Screen.LIST_GAMES, Screen.IN_GAME_OBSERVE
        );
        while (true) {
            drawMenu(chessGrid);
            Screen next = chessGrid.sendKeyPress(cliKeyListener.getNextKeyPress());
            if (next == Screen.IN_GAME_OBSERVE) {continue;}
            return next;
        }
    }

    private Screen inGameLoop() {
        currentChessGrid = new ChessGrid(
                clientLogic.getCurrentGame().game().getBoard().getBoard(), ChessGame.TeamColor.WHITE,
                Screen.LIST_GAMES, Screen.IN_GAME
        );
        while (true) {
            drawMenu(currentChessGrid);
            Screen next = currentChessGrid.sendKeyPress(cliKeyListener.getNextKeyPress());
            if (next == Screen.LIST_GAMES) {clientLogic.leaveGame();}
            else if (next == Screen.IN_GAME) {continue;}
            return next;
        }
    }

    private Screen joinGameLoop() {
        ArrayList<Option> options = new ArrayList<>();
        if (gameToJoin.blackUsername() == null) {
            options.add(new Button("Join as Black team", Screen.IN_GAME));
        } else {
            options.add(new Button("Player " + gameToJoin.blackUsername() + " is on the Black team", Screen.JOIN_GAME));
        }
        if (gameToJoin.whiteUsername() == null) {
            options.add(new Button("Join as White team", Screen.IN_GAME));
        } else {
            options.add(new Button("Player " + gameToJoin.whiteUsername() + " is on the White team", Screen.JOIN_GAME));
        }
        options.add(new Button("Join as observer", Screen.IN_GAME_OBSERVE));
        options.add(new Button("Back", Screen.LIST_GAMES));
        OptionGrid grid = new OptionGrid(
            new Option[][]{Stream.of(
                options.stream()
            ).flatMap(s -> s).toArray(Option[]::new)},
            Screen.LIST_GAMES, Screen.JOIN_GAME);
        while (true) {
            drawMenu(grid);
            Screen next = grid.sendKeyPress(cliKeyListener.getNextKeyPress());
            if (next == Screen.IN_GAME) {
                return attemptJoinGame(grid);
            } else if (next == Screen.IN_GAME_OBSERVE) {
                clientLogic.observeGame(gameToJoin.gameID());
            } else if (next == Screen.JOIN_GAME) {continue;}
            return next;
        }
    }

    private Screen attemptJoinGame(OptionGrid grid) {
        ChessGame.TeamColor color;
        if (grid.getValue(grid.getSelectedRow(), grid.getSelectedColumn()).equals("Join as Black team")) {
            color = ChessGame.TeamColor.BLACK;
        } else {color = ChessGame.TeamColor.WHITE;}
        switch (clientLogic.joinGame(gameToJoin.gameID(), color)) {
            case NOT_LOGGED_IN -> {return Screen.PRE_LOGIN;}
            case TEAM_COLOR_TAKEN -> {
                clientLogic.requestGames();
                gameToJoin = clientLogic.getGameData(gameToJoin.gameID());
                return Screen.JOIN_GAME;
            }
            case SERVER_ERROR -> {drawLines("Unable to connect to server", RowAlign.BOTTOM);}
            case OK -> {return Screen.IN_GAME;}
        }
        return Screen.JOIN_GAME;
    }

    private Screen createGameLoop() {
        OptionGrid grid = new OptionGrid(new Option[][]{{
            new TextField("Game name"),
            new Button("Create Game", Screen.IN_GAME),
            new Button("Back", Screen.LIST_GAMES)
        }}, Screen.LIST_GAMES, Screen.CREATE_GAME);
        while (true) {
            drawMenu(grid);
            Screen next = grid.sendKeyPress(cliKeyListener.getNextKeyPress());
            if (next == Screen.IN_GAME) {
                next = attemptCreateGame(grid);
                if (next == null) {continue;}
            }
            else if (next == Screen.CREATE_GAME) {continue;}
            return next;
        }
    }

    private Screen attemptCreateGame(OptionGrid grid) {
        String gameName = grid.getValue(0, 0);
        ClientLogic.CreateGameResults createGameResults = clientLogic.createGame(gameName);
        switch (createGameResults.createGameResult()) {
            case NOT_LOGGED_IN -> {
                drawLines("Not logged in", RowAlign.BOTTOM);
                return Screen.PRE_LOGIN;
            }
            case SERVER_ERROR -> {
                drawLines("Unable to connect to server", RowAlign.BOTTOM);
                return null;
            }
            case OK -> {}
        }
        clientLogic.requestGames();
        gameToJoin = clientLogic.getGameData(createGameResults.gameID());
        if (gameToJoin == null) {
            return Screen.LIST_GAMES;
        }
        return Screen.JOIN_GAME;
    }

    private Screen listGamesLoop() {
        ArrayList<GameData> gameData = new ArrayList<>();
        switch (clientLogic.requestGames()) {
            case OK -> gameData = clientLogic.getGames();
            case NOT_LOGGED_IN -> {return Screen.PRE_LOGIN;}
            case SERVER_ERROR -> drawLines("Server Error; Unable to list games.", RowAlign.BOTTOM);
        }
        OptionGrid grid = new OptionGrid(new Option[][]{Stream.of(
            Stream.of(new Button("Create New Game", Screen.CREATE_GAME),
            new Button("Join Game:", Screen.LIST_GAMES)),
            gameData.stream().map(game -> new Button(game.gameName(), Screen.JOIN_GAME, game.gameID())),
            Stream.of(new Button("Logout", Screen.PRE_LOGIN))
        ).flatMap(s -> s).toArray(Option[]::new)}, Screen.PRE_LOGIN, Screen.LIST_GAMES);
        while (true) {
            drawMenu(grid);
            Screen next = grid.sendKeyPress(cliKeyListener.getNextKeyPress());
            if (next == Screen.PRE_LOGIN) {
                if (clientLogic.logout() == ClientLogic.LogoutResult.SERVER_ERROR) {
                    drawLines("Unable to connect to server", RowAlign.BOTTOM);
                }
            } else if (next == Screen.JOIN_GAME) {
                gameToJoin = clientLogic.getGameData(grid.getId(grid.getSelectedRow(), grid.getSelectedColumn()));
                if (gameToJoin == null) {return Screen.LIST_GAMES;}
            } else if (next == Screen.LIST_GAMES) {continue;}
            return next;
        }
    }

    private Screen loginLoop() {
        OptionGrid grid = new OptionGrid(new Option[][]{{
            new TextField("Username"),
            new TextField("Password", true),
            new Button("Submit", Screen.LIST_GAMES),
            new Button("Back", Screen.PRE_LOGIN)
        }}, Screen.PRE_LOGIN, Screen.LOGIN);
        while (true) {
            drawMenu(grid);
            Screen next = grid.sendKeyPress(cliKeyListener.getNextKeyPress());
            if (next == Screen.LIST_GAMES) {
                String username = grid.getValue(0, 0);
                String password = grid.getValue(1, 0);
                switch (clientLogic.login(username, password)) {
                    case INCORRECT_CREDENTIALS -> {
                        drawLines("Incorrect username or password", RowAlign.BOTTOM);
                        continue;
                    }
                    case SERVER_ERROR -> {
                        drawLines("Unable to connect to server", RowAlign.BOTTOM);
                        continue;
                    }
                }
            } else if (next == Screen.LOGIN) {continue;}
            return next;
        }
    }

    private Screen registerLoop() {
        OptionGrid grid = new OptionGrid(new Option[][]{{
            new TextField("Username"),
            new TextField("Password", true),
            new TextField("Email"),
            new Button("Submit", Screen.LIST_GAMES),
            new Button("Back", Screen.PRE_LOGIN)
        }}, Screen.PRE_LOGIN, Screen.REGISTER);
        while (true) {
            drawMenu(grid);
            Screen next = grid.sendKeyPress(cliKeyListener.getNextKeyPress());
            if (next == Screen.LIST_GAMES) {
                next = attemptRegister(grid);
                if (next == null) {continue;}
            } else if (next == Screen.REGISTER) {continue;}
            return next;
        }
    }

    private Screen attemptRegister(OptionGrid grid) {
        String username = grid.getValue(0, 0);
        String password = grid.getValue(1, 0);
        String email = grid.getValue(2, 0);
        switch (clientLogic.register(username, password, email)) {
            case OK -> {
                return Screen.LIST_GAMES;
            }
            case BAD_PASSWORD -> {
                drawLines("Password must be at least 8 characters long", RowAlign.BOTTOM);
                return null;
            }
            case USERNAME_TAKEN -> {
                drawLines("Username already taken", RowAlign.BOTTOM);
                return null;
            }
            case SERVER_ERROR -> {
                drawLines("Unable to connect to server", RowAlign.BOTTOM);
                return null;
            }
        }
        return null;
    }

    private Screen preLoginLoop() {
        OptionGrid grid = new OptionGrid(new Option[][]{{
            new Button("Login", Screen.LOGIN),
            new Button("Register", Screen.REGISTER),
            new Button("Quit", Screen.QUIT)
        }}, Screen.QUIT, Screen.PRE_LOGIN);
        while (true) {
            drawMenu(grid);
            Screen next = grid.sendKeyPress(cliKeyListener.getNextKeyPress());
            if (next == Screen.PRE_LOGIN) {continue;}
            return next;
        }
    }

    private void drawMenu(Grid grid) {
        setDimensions();
        drawLines(grid.toString(), RowAlign.CENTER);
        drawLines("———CHESS———", RowAlign.TOP);
        drawLines("Arrow keys to navigate; Enter to select", RowAlign.BOTTOM);
        drawScreen();
    }

    /**
     *  Draws each line in the string centered to the middle of that line
     */
    private void drawLines(String contents, RowAlign rowAlign) {
        int width = 0;
        for (String line : contents.lines().toList()) {
            int lineWidth = line.replaceAll("\\e\\[[0-9;]*[a-zA-Z]|\\p{Cntrl}", "").length();
            if (lineWidth > width) {width = lineWidth;}
        }
        for (String line : contents.lines().toList()) {
            StringBuilder buffer = screenBufferCenter;
            switch (rowAlign) {
                case TOP -> buffer = screenBufferTop;
                case BOTTOM -> buffer = screenBufferBottom;
            }
            buffer.repeat(" ", (terminalWidth - width) / 2);
            buffer.append(line);
            buffer.append("\r\n");
        }
    }

    private void drawScreen() {
        StringBuilder entireBuffer = new StringBuilder();
        System.out.print(ERASE_SCREEN);
        int linesCenter = (int) screenBufferCenter.toString().lines().count();
        int linesTop = (int) screenBufferTop.toString().lines().count();
        int linesBottom = (int) screenBufferBottom.toString().lines().count();
        entireBuffer.append(screenBufferTop);
        entireBuffer.repeat("\r\n", ((terminalHeight - linesCenter) / 2) - linesTop);
        entireBuffer.append(screenBufferCenter);
        entireBuffer.repeat("\r\n", ((terminalHeight - linesCenter + 1) / 2) - linesBottom);
        entireBuffer.append(screenBufferBottom.toString().stripTrailing());
        System.out.print(entireBuffer);
        System.out.flush();
        previousBufferTop = new StringBuilder(screenBufferTop);
        previousBufferCenter = new StringBuilder(screenBufferCenter);
        previousBufferBottom = new StringBuilder(screenBufferBottom);
        screenBufferTop = new StringBuilder();
        screenBufferCenter = new StringBuilder();
        screenBufferBottom = new StringBuilder();
    }

    /**
     * Redraws the last screen with current buffers added in.
     */
    public void redrawScreen() {
        screenBufferTop = new StringBuilder(previousBufferTop.toString() + screenBufferTop);
        screenBufferCenter = new StringBuilder(previousBufferCenter.toString() + screenBufferCenter);
        screenBufferBottom = new StringBuilder(previousBufferBottom.toString() + screenBufferBottom);
        drawScreen();
    }

    public void drawNotification(String message) {
        drawLines(message, RowAlign.BOTTOM);
        redrawScreen();
    }

    private static String runBashCommand(String command) throws IOException, InterruptedException {
        Process process = new ProcessBuilder("sh", "-c", command).redirectErrorStream(true).start();
        String output = new String(process.getInputStream().readAllBytes());
        process.waitFor();
        return output;
    }

    private static void revertTerminal() {
        try {
            runBashCommand("stty echo icanon < /dev/tty");
        }
        catch (IOException | InterruptedException e) {
            System.err.println("Error restoring terminal to previous state");
        }
        System.out.print(ERASE_SCREEN + EXIT_ALT_SCREEN + RESET_ALL_FORMATTING + SHOW_CURSOR + "Goodbye!\r\n");
        System.out.flush();
    }
}
