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
    private MenuScreen currentScreen;
    private GameData gameToJoin;
    private ChessGrid currentChessGrid;

    public CommandLineUI(ClientLogic clientLogic) {
        this.clientLogic = clientLogic;
    }

    public void startUI() {
        new Thread(this::startUiThread).start();
    }

    private void startUiThread() {
        this.currentScreen = MenuScreen.PRE_LOGIN;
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
                case IN_GAME_OBSERVE -> {
                    observeGameLoop();
                    currentScreen = MenuScreen.LIST_GAMES;
                }
                case QUIT -> {break ui;}
            }
        }

        revertTerminal();
    }

    private MenuScreen inGameLoop() {
        currentChessGrid = new ChessGrid(
                clientLogic.getCurrentGame().game().getBoard().getBoard(), clientLogic.getMyColor(),
                InGameScreen.MENU, InGameScreen.PIECE_SELECT, clientLogic
        );
        InGameScreen screen = InGameScreen.PIECE_SELECT;
        while (true) {
            if (clientLogic.isGameOver()) {return MenuScreen.IN_GAME_OBSERVE;}
            switch (screen) {
                case PIECE_SELECT -> screen = selectPieceLoop();
                case MOVE_SELECT -> screen = selectMoveLoop();
                case MAKE_MOVE -> screen = InGameScreen.PIECE_SELECT;
                case RESIGN -> {return MenuScreen.IN_GAME_OBSERVE;}
                case MENU -> screen = inGameMenuLoop();
                case LEAVE -> {return MenuScreen.LIST_GAMES;}
            }
        }
    }

    private void observeGameLoop() {
        currentChessGrid = new ChessGrid(
                clientLogic.getCurrentGame().game().getBoard().getBoard(), ChessGame.TeamColor.WHITE,
                InGameScreen.LEAVE, InGameScreen.PIECE_SELECT, clientLogic
        );
        InGameScreen screen = InGameScreen.PIECE_SELECT;
        ui: while (true) {
            switch (screen) {
                case PIECE_SELECT -> screen = selectPieceLoop();
                case MOVE_SELECT -> screen = observeMoveLoop();
                case MENU, LEAVE -> {break ui;}
            }
        }
        clientLogic.leaveGame();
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

    private InGameScreen observeMoveLoop() {
        currentChessGrid.selectPieceToMove();
        currentChessGrid.changeScreens(InGameScreen.PIECE_SELECT, InGameScreen.MOVE_OBSERVE);
        currentChessGrid.updateGrid(clientLogic.getCurrentGame().game().getBoard().getBoard());
        while (true) {
            drawMenu(currentChessGrid);
            InGameScreen next = currentChessGrid.sendKeyPress(cliKeyListener.getNextKeyPress());
            if (next == InGameScreen.MOVE_OBSERVE) {continue;}
            else if (next == InGameScreen.MAKE_MOVE) {continue;}
            return next;
        }
    }

    private InGameScreen selectMoveLoop() {
        currentChessGrid.selectPieceToMove();
        currentChessGrid.changeScreens(InGameScreen.PIECE_SELECT, InGameScreen.MOVE_SELECT);
        currentChessGrid.updateGrid(clientLogic.getCurrentGame().game().getBoard().getBoard());
        while (true) {
            drawMenu(currentChessGrid);
            InGameScreen next = currentChessGrid.sendKeyPress(cliKeyListener.getNextKeyPress());
            if (next == InGameScreen.MOVE_SELECT) {continue;}
            else if (next == InGameScreen.MAKE_MOVE) {
                ChessGame game = clientLogic.getCurrentGame().game();
                if (game.getTeamTurn() != game.getBoard().getPiece(currentChessGrid.getMoveStart()).getTeamColor()) {
                    continue;
                }
                ChessMove move = new ChessMove(currentChessGrid.getMoveStart(), currentChessGrid.getMoveEnd(), null);
                if (clientLogic.needsPromotion(move)) {
                    ChessPiece.PieceType type = pickPromotionLoop();
                    if (type == null) {return InGameScreen.MOVE_SELECT;}
                    move = new ChessMove(move.getStartPosition(), move.getEndPosition(), type);
                }
                if (clientLogic.makeMove(move) == ClientLogic.MakeMoveResult.SERVER_ERROR) {
                    drawLines("Server error; unable to make move.", RowAlign.BOTTOM);
                }
            }
            return next;
        }
    }

    private ChessPiece.PieceType pickPromotionLoop() {
        OptionGrid grid = new OptionGrid(new Option[][]{{
            new Button("Rook", InGameScreen.MAKE_MOVE),
            new Button("Knight", InGameScreen.MAKE_MOVE),
            new Button("Bishop", InGameScreen.MAKE_MOVE),
            new Button("Queen", InGameScreen.MAKE_MOVE),
            new Button("Cancel", InGameScreen.MOVE_SELECT)
        }}, InGameScreen.MOVE_SELECT, InGameScreen.PICK_PROMOTION);
        while (true) {
            drawMenu(grid);
            InGameScreen next = (InGameScreen) grid.sendKeyPress(cliKeyListener.getNextKeyPress());
            if (next == InGameScreen.MAKE_MOVE) {
                switch (grid.getValue(grid.getSelectedRow(), grid.getSelectedColumn())){
                    case "Rook" -> {return ChessPiece.PieceType.ROOK;}
                    case "Knight" -> {return ChessPiece.PieceType.KNIGHT;}
                    case "Bishop" -> {return ChessPiece.PieceType.BISHOP;}
                    case "Queen" -> {return ChessPiece.PieceType.QUEEN;}
                }
            } else if (next == InGameScreen.PICK_PROMOTION) {continue;}
            else {return null;}
        }
    }

    private InGameScreen selectPieceLoop() {
        currentChessGrid.changeScreens(InGameScreen.MENU, InGameScreen.PIECE_SELECT);
        currentChessGrid.updateGrid(clientLogic.getCurrentGame().game().getBoard().getBoard());
        while (true) {
            drawMenu(currentChessGrid);
            InGameScreen next = currentChessGrid.sendKeyPress(cliKeyListener.getNextKeyPress());
            if (next == InGameScreen.PIECE_SELECT) {continue;}
            return next;
        }
    }

    private InGameScreen inGameMenuLoop() {
        OptionGrid grid = new OptionGrid(new Option[][]{{
            new Button("Resume", InGameScreen.PIECE_SELECT),
            new Button("Give Up", InGameScreen.RESIGN),
            new Button("Leave Game", InGameScreen.LEAVE)
        }}, InGameScreen.PIECE_SELECT, InGameScreen.MENU);
        while (true) {
            drawMenu(grid);
            InGameScreen next = (InGameScreen) grid.sendKeyPress(cliKeyListener.getNextKeyPress());
            if (next == InGameScreen.MENU) {continue;}
            else if (next == InGameScreen.RESIGN) {
                if (!confirmResignLoop()) {continue;}
                if (clientLogic.resign() == ClientLogic.ResignResult.SERVER_ERROR) {
                    drawLines("Server error; unable to resign.", RowAlign.BOTTOM);
                }
            } else if (next == InGameScreen.LEAVE) {clientLogic.leaveGame();}
            return next;
        }
    }

    private boolean confirmResignLoop() {
        OptionGrid grid = new OptionGrid(new Option[][]{{
            new Button("Yes, really give up", InGameScreen.REALLY_RESIGN),
            new Button("No, keep playing", InGameScreen.MENU)
        }}, InGameScreen.MENU, InGameScreen.RESIGN);
        while (true) {
            drawMenu(grid);
            InGameScreen next = (InGameScreen) grid.sendKeyPress(cliKeyListener.getNextKeyPress());
            if (next == InGameScreen.REALLY_RESIGN) {
                return true;
            } else if (next == InGameScreen.RESIGN) {
                continue;
            }
            return false;
        }
    }

    private MenuScreen joinGameLoop() {
        ArrayList<Option> options = new ArrayList<>();
        if (!(gameToJoin.game().isInStalemate(ChessGame.TeamColor.WHITE)
                || gameToJoin.game().isInStalemate(ChessGame.TeamColor.BLACK)
                || gameToJoin.game().isInCheckmate(ChessGame.TeamColor.WHITE)
                || gameToJoin.game().isInCheckmate(ChessGame.TeamColor.BLACK)
                || gameToJoin.game().getWinner() != null)) {
            if (gameToJoin.blackUsername() == null) {
                options.add(new Button("Join as Black team", MenuScreen.IN_GAME));
            } else if (gameToJoin.blackUsername().equals(clientLogic.getUsername())) {
                options.add(new Button("Re-Join as Black team", MenuScreen.IN_GAME));
            } else {
                options.add(new Button("Player " + gameToJoin.blackUsername() + " is on the Black team", MenuScreen.JOIN_GAME));
            }
            if (gameToJoin.whiteUsername() == null) {
                options.add(new Button("Join as White team", MenuScreen.IN_GAME));
            } else if (gameToJoin.whiteUsername().equals(clientLogic.getUsername())) {
                options.add(new Button("Re-Join as White team", MenuScreen.IN_GAME));
            } else {
                options.add(new Button("Player " + gameToJoin.whiteUsername() + " is on the White team", MenuScreen.JOIN_GAME));
            }
        }
        options.add(new Button("Join as observer", MenuScreen.IN_GAME_OBSERVE));
        options.add(new Button("Back", MenuScreen.LIST_GAMES));
        OptionGrid grid = new OptionGrid(
            new Option[][]{Stream.of(
                options.stream()
            ).flatMap(s -> s).toArray(Option[]::new)},
            MenuScreen.LIST_GAMES, MenuScreen.JOIN_GAME);
        while (true) {
            drawMenu(grid);
            MenuScreen next = (MenuScreen) grid.sendKeyPress(cliKeyListener.getNextKeyPress());
            if (next == MenuScreen.IN_GAME) {return attemptJoinGame(grid);}
            else if (next == MenuScreen.IN_GAME_OBSERVE) {
                if (clientLogic.observeGame(gameToJoin.gameID()) == ClientLogic.ObserveGameResult.SERVER_ERROR) {
                    drawLines("Unable to connect to server", RowAlign.BOTTOM);
                    continue;
                }
            }
            else if (next == MenuScreen.JOIN_GAME) {continue;}
            return next;
        }
    }

    private MenuScreen attemptJoinGame(OptionGrid grid) {
        ChessGame.TeamColor color;
        String whichTeam = grid.getValue(grid.getSelectedRow(), grid.getSelectedColumn());
        if (whichTeam.equals("Join as Black team") || whichTeam.equals("Re-Join as Black team")) {
            color = ChessGame.TeamColor.BLACK;
        } else {color = ChessGame.TeamColor.WHITE;}
        switch (clientLogic.joinGame(gameToJoin.gameID(), color)) {
            case NOT_LOGGED_IN -> {return MenuScreen.PRE_LOGIN;}
            case TEAM_COLOR_TAKEN -> {
                clientLogic.requestGames();
                gameToJoin = clientLogic.getGameData(gameToJoin.gameID());
                return MenuScreen.JOIN_GAME;
            }
            case SERVER_ERROR -> {drawLines("Unable to connect to server", RowAlign.BOTTOM);}
            case OK -> {return MenuScreen.IN_GAME;}
        }
        return MenuScreen.JOIN_GAME;
    }

    private MenuScreen createGameLoop() {
        OptionGrid grid = new OptionGrid(new Option[][]{{
            new TextField("Game name"),
            new Button("Create Game", MenuScreen.IN_GAME),
            new Button("Back", MenuScreen.LIST_GAMES)
        }}, MenuScreen.LIST_GAMES, MenuScreen.CREATE_GAME);
        while (true) {
            drawMenu(grid);
            MenuScreen next = (MenuScreen) grid.sendKeyPress(cliKeyListener.getNextKeyPress());
            if (next == MenuScreen.IN_GAME) {
                next = attemptCreateGame(grid);
                if (next == null) {continue;}
            }
            else if (next == MenuScreen.CREATE_GAME) {continue;}
            return next;
        }
    }

    private MenuScreen attemptCreateGame(OptionGrid grid) {
        String gameName = grid.getValue(0, 0);
        ClientLogic.CreateGameResults createGameResults = clientLogic.createGame(gameName);
        switch (createGameResults.createGameResult()) {
            case NOT_LOGGED_IN -> {
                drawLines("Not logged in", RowAlign.BOTTOM);
                return MenuScreen.PRE_LOGIN;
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
            return MenuScreen.LIST_GAMES;
        }
        return MenuScreen.JOIN_GAME;
    }

    private MenuScreen listGamesLoop() {
        ArrayList<GameData> gameData = new ArrayList<>();
        switch (clientLogic.requestGames()) {
            case OK -> gameData = clientLogic.getGames();
            case NOT_LOGGED_IN -> {return MenuScreen.PRE_LOGIN;}
            case SERVER_ERROR -> drawLines("Server Error; Unable to list games.", RowAlign.BOTTOM);
        }
        OptionGrid grid = new OptionGrid(new Option[][]{Stream.of(
            Stream.of(new Button("Create New Game", MenuScreen.CREATE_GAME),
            new Button("Join Game:", MenuScreen.LIST_GAMES)),
            gameData.stream().map(game -> new Button(game.gameName(), MenuScreen.JOIN_GAME, game.gameID())),
            Stream.of(new Button("Logout", MenuScreen.PRE_LOGIN))
        ).flatMap(s -> s).toArray(Option[]::new)}, MenuScreen.PRE_LOGIN, MenuScreen.LIST_GAMES);
        while (true) {
            drawMenu(grid);
            MenuScreen next = (MenuScreen) grid.sendKeyPress(cliKeyListener.getNextKeyPress());
            if (next == MenuScreen.PRE_LOGIN) {
                if (clientLogic.logout() == ClientLogic.LogoutResult.SERVER_ERROR) {
                    drawLines("Unable to connect to server", RowAlign.BOTTOM);
                }
            } else if (next == MenuScreen.JOIN_GAME) {
                gameToJoin = clientLogic.getGameData(grid.getId(grid.getSelectedRow(), grid.getSelectedColumn()));
                if (gameToJoin == null) {return MenuScreen.LIST_GAMES;}
            } else if (next == MenuScreen.LIST_GAMES) {continue;}
            return next;
        }
    }

    private MenuScreen loginLoop() {
        OptionGrid grid = new OptionGrid(new Option[][]{{
            new TextField("Username"),
            new TextField("Password", true),
            new Button("Submit", MenuScreen.LIST_GAMES),
            new Button("Back", MenuScreen.PRE_LOGIN)
        }}, MenuScreen.PRE_LOGIN, MenuScreen.LOGIN);
        while (true) {
            drawMenu(grid);
            MenuScreen next = (MenuScreen) grid.sendKeyPress(cliKeyListener.getNextKeyPress());
            if (next == MenuScreen.LIST_GAMES) {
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
            } else if (next == MenuScreen.LOGIN) {continue;}
            return next;
        }
    }

    private MenuScreen registerLoop() {
        OptionGrid grid = new OptionGrid(new Option[][]{{
            new TextField("Username"),
            new TextField("Password", true),
            new TextField("Email"),
            new Button("Submit", MenuScreen.LIST_GAMES),
            new Button("Back", MenuScreen.PRE_LOGIN)
        }}, MenuScreen.PRE_LOGIN, MenuScreen.REGISTER);
        while (true) {
            drawMenu(grid);
            MenuScreen next = (MenuScreen) grid.sendKeyPress(cliKeyListener.getNextKeyPress());
            if (next == MenuScreen.LIST_GAMES) {
                next = attemptRegister(grid);
                if (next == null) {continue;}
            } else if (next == MenuScreen.REGISTER) {continue;}
            return next;
        }
    }

    private MenuScreen attemptRegister(OptionGrid grid) {
        String username = grid.getValue(0, 0);
        String password = grid.getValue(1, 0);
        String email = grid.getValue(2, 0);
        switch (clientLogic.register(username, password, email)) {
            case OK -> {return MenuScreen.LIST_GAMES;}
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

    private MenuScreen preLoginLoop() {
        OptionGrid grid = new OptionGrid(new Option[][]{{
            new Button("Login", MenuScreen.LOGIN),
            new Button("Register", MenuScreen.REGISTER),
            new Button("Quit", MenuScreen.QUIT)
        }}, MenuScreen.QUIT, MenuScreen.PRE_LOGIN);
        while (true) {
            drawMenu(grid);
            MenuScreen next = (MenuScreen) grid.sendKeyPress(cliKeyListener.getNextKeyPress());
            if (next == MenuScreen.PRE_LOGIN) {continue;}
            return next;
        }
    }

    private void drawMenu(Grid grid) {
        setDimensions();
        drawLines(grid.toString(), RowAlign.CENTER);
        drawLines("———CHESS———", RowAlign.TOP);
        if (grid instanceof ChessGrid) {
            String white = clientLogic.getCurrentGame().whiteUsername();
            String black = clientLogic.getCurrentGame().blackUsername();
            StringBuilder players = new StringBuilder();
            if (white != null) {players.append("White team: ").append(white).append("   ");}
            if (black != null) {players.append("Black team: ").append(black);}
            drawLines(players.toString(), RowAlign.TOP);
            if (clientLogic.getCurrentGame().game().getTeamTurn() == ChessGame.TeamColor.WHITE) {
                drawLines("White team's turn!", RowAlign.TOP);
            } else {
                drawLines("Black team's turn!", RowAlign.TOP);
            }
        }
        drawLines("Arrow keys to navigate; Enter to select; Escape to go back", RowAlign.BOTTOM);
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
        try {runBashCommand("stty echo icanon < /dev/tty");}
        catch (IOException | InterruptedException e) {
            System.err.println("Error restoring terminal to previous state");
        }
        System.out.print(ERASE_SCREEN + EXIT_ALT_SCREEN + RESET_ALL_FORMATTING + SHOW_CURSOR + "Goodbye!\r\n");
        System.out.flush();
    }
}
