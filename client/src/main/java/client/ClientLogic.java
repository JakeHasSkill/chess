package client;

import jakarta.websocket.DeploymentException;
import jakarta.websocket.EncodeException;
import ui.CommandLineUI;
import chess.*;
import model.*;
import websocket.commands.UserGameCommand;
import websocket.messages.ServerMessage;

import java.io.IOException;
import java.net.URISyntaxException;
import java.util.ArrayList;

public class ClientLogic {
    private final ServerFacade serverFacade;
    private AuthData currentAuthData;
    private GameData currentGame;
    private boolean gameOver;
    private ChessGame.TeamColor myColor;
    private ArrayList<GameData> gameList;
    private final CommandLineUI ui;

    public ClientLogic() {
        serverFacade = new ServerFacade("localhost:8080", this);
        gameList = new ArrayList<>();
        gameOver = false;
        ui = new CommandLineUI(this);
        ui.startUI();
    }

    public void receiveMessage(ServerMessage message) {
        ServerMessage.ServerMessageType type = message.serverMessageType;
        switch (type) {
            case LOAD_GAME -> {
                currentGame = message.game;
                ui.updateCurrentChessGrid();
            }
            case ERROR -> ui.drawNotification(message.getMessage());
            case NOTIFICATION -> {
                if (message.getMessage().equals("Stalemate!") || message.getMessage().contains("gave up")) {
                    gameOver = true;
                }
                ui.drawNotification(message.getMessage());
            }
        }
    }

    public GameData getCurrentGame() {
        return currentGame;
    }

    public boolean isGameOver() {
        return gameOver;
    }

    public enum LoginResult {
        OK, INCORRECT_CREDENTIALS, SERVER_ERROR
    }

    public LoginResult login(String username, String password) {
        try {currentAuthData = serverFacade.login(username, password);}
        catch (InvalidCredentials e) {return LoginResult.INCORRECT_CREDENTIALS;}
        catch (ServerError e) {return LoginResult.SERVER_ERROR;}
        return LoginResult.OK;
    }

    public enum RegisterResult {
        OK, USERNAME_TAKEN, BAD_PASSWORD, SERVER_ERROR
    }

    public RegisterResult register(String username, String password, String email) {
        if (password.length() < 8) {return RegisterResult.BAD_PASSWORD;}
        try {currentAuthData = serverFacade.register(username, password, email);}
        catch (ServerError e) {return RegisterResult.SERVER_ERROR;}
        catch (UsernameTaken e) {return RegisterResult.USERNAME_TAKEN;}
        return RegisterResult.OK;
    }

    public enum LogoutResult {
        OK, SERVER_ERROR, NOT_LOGGED_IN
    }

    public LogoutResult logout() {
        try {serverFacade.logout(currentAuthData.authToken());}
        catch (NotLoggedIn e) {return LogoutResult.NOT_LOGGED_IN;}
        catch (ServerError e) {return LogoutResult.SERVER_ERROR;}
        this.currentAuthData = null;
        return LogoutResult.OK;
    }

    public record CreateGameResults(CreateGameResult createGameResult, int gameID) {};

    public enum CreateGameResult {
        OK, NOT_LOGGED_IN, SERVER_ERROR;
    }

    public CreateGameResults createGame(String name) {
        int gameID;
        try {gameID = serverFacade.createGame(currentAuthData.authToken(), new GameData(0, null, null, name, new ChessGame()));}
        catch (NotLoggedIn e) {return new CreateGameResults(CreateGameResult.NOT_LOGGED_IN, 0);}
        catch (ServerError e) {return new CreateGameResults(CreateGameResult.SERVER_ERROR, 0);}
        return new CreateGameResults(CreateGameResult.OK, gameID);
    }

    public enum ListGamesResult {
        OK, NOT_LOGGED_IN, SERVER_ERROR
    }

    public ListGamesResult requestGames() {
        gameOver = false;
        try {gameList = serverFacade.listGames(currentAuthData.authToken());}
        catch (NotLoggedIn e) {return ListGamesResult.NOT_LOGGED_IN;}
        catch (ServerError e) {return ListGamesResult.SERVER_ERROR;}
        return ListGamesResult.OK;
    }

    public ArrayList<GameData> getGames() {
        return gameList;
    }

    public GameData getGameData(int gameID) {
        for (GameData game : gameList) {
            if (gameID == game.gameID()) {return game;}
        }
        return null;
    }

    public enum JoinGameResult {
        OK, TEAM_COLOR_TAKEN, SERVER_ERROR, NOT_LOGGED_IN
    }

    public JoinGameResult joinGame(int gameID, ChessGame.TeamColor color) {
        myColor = color;
        if (color == ChessGame.TeamColor.WHITE && getGameData(gameID).whiteUsername() != null) {
            if (getGameData(gameID).whiteUsername().equals(currentAuthData.username())) {

            }
        } else if (color == ChessGame.TeamColor.BLACK && getGameData(gameID).blackUsername() != null) {
            if (getGameData(gameID).blackUsername().equals(currentAuthData.username())) {

            }
        } else {
            try {serverFacade.joinGame(currentAuthData.authToken(), new JoinData(color, gameID));}
            catch (TeamColorTaken e) {return JoinGameResult.TEAM_COLOR_TAKEN;}
            catch (ServerError e) {return JoinGameResult.SERVER_ERROR;}
            catch (NotLoggedIn e) {return JoinGameResult.NOT_LOGGED_IN;}
        }

        requestGames();
        currentGame = getGameData(gameID);

        try {serverFacade.startWebSocket();}
        catch (URISyntaxException | IOException |DeploymentException e) {return JoinGameResult.SERVER_ERROR;}
        try {
            serverFacade.sendCommand(new UserGameCommand(UserGameCommand.CommandType.CONNECT, currentAuthData.authToken(), currentGame.gameID()));
        } catch (EncodeException | IOException e) {
            return JoinGameResult.SERVER_ERROR;
        }

        return JoinGameResult.OK;
    }

    public enum LeaveGameResult {
        OK, SERVER_ERROR
    }

    public LeaveGameResult leaveGame() {
        try {
            serverFacade.sendCommand(new UserGameCommand(UserGameCommand.CommandType.LEAVE, currentAuthData.authToken(), currentGame.gameID()));
            serverFacade.stopWebSocket();
        }
        catch (IOException | EncodeException e) {return LeaveGameResult.SERVER_ERROR;}
        return LeaveGameResult.OK;
    }

    public ChessGame.TeamColor getMyColor() {
        return myColor;
    }

    public String getUsername() {
        if (currentAuthData == null) {return null;}
        return currentAuthData.username();
    }

    public enum ObserveGameResult {
        OK, SERVER_ERROR
    }

    public ObserveGameResult observeGame(int gameID) {
        requestGames();
        currentGame = getGameData(gameID);
        myColor = ChessGame.TeamColor.WHITE;
        try {serverFacade.startWebSocket();}
        catch (URISyntaxException | IOException |DeploymentException e) {return ObserveGameResult.SERVER_ERROR;}
        try {
            serverFacade.sendCommand(new UserGameCommand(UserGameCommand.CommandType.CONNECT, currentAuthData.authToken(), currentGame.gameID()));
        } catch (EncodeException | IOException e) {
            return ObserveGameResult.SERVER_ERROR;
        }
        return ObserveGameResult.OK;
    }

    public ArrayList<ChessPosition> getMoves(ChessPosition position) {
        ArrayList<ChessPosition> result = new ArrayList<>();
        for (ChessMove move : currentGame.game().validMoves(position)) {
            result.add(move.getEndPosition());
        }
        return result;
    }

    public enum ResignResult {
        OK, SERVER_ERROR
    }

    public ResignResult resign() {
        try {
            serverFacade.sendCommand(new UserGameCommand(UserGameCommand.CommandType.RESIGN, currentAuthData.authToken(), currentGame.gameID()));
        } catch (EncodeException | IOException e) {
            return ResignResult.SERVER_ERROR;
        }
        return ResignResult.OK;
    }

    public enum MakeMoveResult {
        OK, SERVER_ERROR
    }

    public MakeMoveResult makeMove(ChessMove move) {
        try {
            serverFacade.sendCommand(new UserGameCommand(UserGameCommand.CommandType.MAKE_MOVE,
                    currentAuthData.authToken(), currentGame.gameID(), move));
        } catch (EncodeException | IOException e) {
            return MakeMoveResult.SERVER_ERROR;
        }
        return MakeMoveResult.OK;
    }

    public boolean needsPromotion(ChessMove move) {
        ArrayList<ChessMove> moves = (ArrayList<ChessMove>) currentGame.game().validMoves(move.getStartPosition());
        if (!moves.contains(move)) {
            return moves.contains(new ChessMove(move.getStartPosition(), move.getEndPosition(), ChessPiece.PieceType.ROOK));
        }
        return false;
    }
}
