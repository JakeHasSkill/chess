package service;

import chess.ChessGame;
import chess.InvalidMoveException;
import dataaccess.DataAccess;
import dataaccess.DataAccessException;
import model.AuthData;
import model.GameData;
import server.ServerWebSocket;
import websocket.commands.UserGameCommand;
import websocket.messages.ServerMessage;
import static websocket.messages.ServerMessage.ServerMessageType.*;

import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class InGameLogicService {
    private final DataAccess database;
    private ServerWebSocket serverWebSocket;
    private Map<Integer, Set<String>> connectedUsers;

    public InGameLogicService(DataAccess databaseReference) {
        this.database = databaseReference;
        this.connectedUsers = new ConcurrentHashMap<>();
    }

    public void setServerWebSocket(ServerWebSocket serverWebSocket) {
        this.serverWebSocket = serverWebSocket;
    }

    public void userCommand(UserGameCommand command, String username) {
        if (command.getGameID() == null) {
            serverWebSocket.sendError(username, "GameID cannot be null");
            return;
        }
        GameData gameData;
        try {gameData = database.getGameData(command.getGameID());}
        catch (DataAccessException e) {
            serverWebSocket.sendError(username, "Unable to access database");
            return;
        }
        if (gameData == null) {
            serverWebSocket.sendError(username, "Invalid GameID");
            return;
        }
        switch (command.getCommandType()) {
            case CONNECT -> userConnect(command, username, gameData);
            case MAKE_MOVE -> makeMove(command, username, gameData);
            case RESIGN -> resign(command, username, gameData);
            case LEAVE -> leave(command, username, gameData);
        }
    }

    private void userConnect(UserGameCommand command, String username, GameData gameData) {
        serverWebSocket.sendServerMessage(new ServerMessage(LOAD_GAME, gameData), username);
        connectedUsers.putIfAbsent(gameData.gameID(), ConcurrentHashMap.newKeySet());
        connectedUsers.get(gameData.gameID()).add(username);
        Set<String> users = new HashSet<>(connectedUsers.get(gameData.gameID()));
        users.remove(username);
        for (String user : users) {
            if (username.equals(gameData.whiteUsername())) {
                serverWebSocket.sendServerMessage(new ServerMessage(NOTIFICATION, "User " + username + " connected to the game as the White team!"), user);
            } else if (username.equals(gameData.blackUsername())) {
                serverWebSocket.sendServerMessage(new ServerMessage(NOTIFICATION, "User " + username + " connected to the game as the Black team!"), user);
            } else {
                serverWebSocket.sendServerMessage(new ServerMessage(NOTIFICATION, "User " + username + " connected to the game as an observer!"), user);
            }
        }
    }

    private void makeMove(UserGameCommand command, String username, GameData gameData) {
        if (gameData.game() == null) {
            serverWebSocket.sendError(username, "Game doesn't exist!");
            System.err.println("Game doesn't exist: " + gameData + " | gameID: " + command.getGameID());
            return;
        }
        if (gameData.game().getWinner() != null) {
            serverWebSocket.sendError(username, gameData.game().getWinner().name() + " team already won!");
            return;
        }
        ChessGame.TeamColor moveColor = gameData.game().getBoard().getPiece(command.getMove().getStartPosition()).getTeamColor();
        String pieceOwnerUsername;
        if (moveColor == ChessGame.TeamColor.WHITE) {
            pieceOwnerUsername = gameData.whiteUsername();
        } else {
            pieceOwnerUsername = gameData.blackUsername();
        }
        if (!username.equals(pieceOwnerUsername)) {
            serverWebSocket.sendError(username, "That's not your piece.");
            return;
        }
        if (gameData.game().getTeamTurn() != moveColor) {
            serverWebSocket.sendError(username, "It's not your turn!");
            return;
        }
        try {
            gameData.game().makeMove(command.getMove());
        } catch (InvalidMoveException e) {
            serverWebSocket.sendError(username, e.getMessage());
            return;
        }
        try {database.editGameData(gameData);}
        catch (DataAccessException e) {
            serverWebSocket.sendError(username, "Unable to access database");
            return;
        }
        serverWebSocket.sendServerMessage(new ServerMessage(LOAD_GAME, gameData), username);
        ServerMessage checkMessage = null;
        if (gameData.game().isInCheck(ChessGame.TeamColor.WHITE)) {
            checkMessage = new ServerMessage(NOTIFICATION, "White team (" + gameData.whiteUsername() + ") is in check!");
        } else if (gameData.game().isInCheck(ChessGame.TeamColor.BLACK)) {
            checkMessage = new ServerMessage(NOTIFICATION, "Black team (" + gameData.blackUsername() + ") is in check!");
        }
        if (checkMessage != null) {
            for (String user : connectedUsers.get(gameData.gameID())) {
                serverWebSocket.sendServerMessage(checkMessage, user);
            }
        }
        ServerMessage winMessage = null;
        if (gameData.game().isInCheckmate(ChessGame.TeamColor.WHITE)) {
            winMessage = new ServerMessage(NOTIFICATION, "Black team (" + gameData.blackUsername() + ") won!");
        } else if (gameData.game().isInCheckmate(ChessGame.TeamColor.BLACK)) {
            winMessage = new ServerMessage(NOTIFICATION, "White team (" + gameData.whiteUsername() + ") won!");
        } else if (gameData.game().isInStalemate(ChessGame.TeamColor.WHITE) || gameData.game().isInStalemate(ChessGame.TeamColor.BLACK)) {
            winMessage = new ServerMessage(NOTIFICATION, "Stalemate!");
        }
        if (winMessage != null) {
            for (String user : connectedUsers.get(gameData.gameID())) {
                serverWebSocket.sendServerMessage(winMessage, user);
            }
        }
        Set<String> users = new HashSet<>(connectedUsers.get(gameData.gameID()));
        users.remove(username);
        for (String user : users) {
            serverWebSocket.sendServerMessage(new ServerMessage(LOAD_GAME, gameData), user);
            serverWebSocket.sendServerMessage(new ServerMessage(
                    NOTIFICATION, "User " + username + " made a move: " + command.getMove().toStringFancy()), user);
            if (winMessage != null) {
                serverWebSocket.sendServerMessage(winMessage, user);
            }
        }
    }

    private void resign(UserGameCommand command, String username, GameData gameData) {
        if (!(username.equals(gameData.whiteUsername()) || username.equals(gameData.blackUsername()))) {
            serverWebSocket.sendError(username, "You aren't a player in that game.");
            return;
        }
        if (gameData.game().getWinner() != null) {
            serverWebSocket.sendError(username, gameData.game().getWinner().name() + " team already won!");
            return;
        }
        ChessGame.TeamColor winner;
        if (username.equals(gameData.whiteUsername())) {
            winner = ChessGame.TeamColor.BLACK;
        } else {winner = ChessGame.TeamColor.WHITE;}
        gameData.game().setWinner(winner);
        try {database.editGameData(gameData);}
        catch (DataAccessException e) {
            serverWebSocket.sendError(username, "Unable to access database");
            return;
        }
        ServerMessage message;
        if (winner == ChessGame.TeamColor.WHITE) {
            message = new ServerMessage(NOTIFICATION, "Black team (" + username + ") gave up, white team wins!");
        } else {
            message = new ServerMessage(NOTIFICATION, "White team (" + username + ") gave up, black team wins!");
        }
        for (String user : connectedUsers.get(gameData.gameID())) {
            serverWebSocket.sendServerMessage(message, user);
        }
    }

    private void leave(UserGameCommand command, String username, GameData gameData) {
        // TODO: Take this out, other players shouldn't be able to join a game you left in your spot
        if (username.equals(gameData.whiteUsername())) {
            gameData = new GameData(gameData.gameID(), null, gameData.blackUsername(), gameData.gameName(), gameData.game());
        } else if (username.equals(gameData.blackUsername())) {
            gameData = new GameData(gameData.gameID(), gameData.whiteUsername(), null, gameData.gameName(), gameData.game());
        }
        try {database.editGameData(gameData);}
        catch (DataAccessException e) {
            serverWebSocket.sendError(username, "Unable to access database");
            return;
        }
        connectedUsers.get(gameData.gameID()).remove(username);
        for (String user : connectedUsers.get(gameData.gameID())) {
            serverWebSocket.sendServerMessage(new ServerMessage(NOTIFICATION, "User " + username + " left the game."), user);
        }
    }

    public void abruptDisconnect(String username) {
        for (Set<String> game : connectedUsers.values()) {
            if (game.removeAll(Collections.singleton(username))) {
                for (String user : game) {
                    serverWebSocket.sendServerMessage(new ServerMessage(NOTIFICATION, "User " + username + " disconnected."), user);
                }
            }
        }
    }

    public static AuthData validateAuthToken(String authToken, DataAccess database) throws DataAccessException {
        if (authToken == null) {throw new InvalidAuthToken("AuthToken cannot be null");}
        AuthData authData = database.getAuthData(authToken);
        if (authData == null) {throw new InvalidAuthToken("Invalid AuthToken");}
        return authData;
    }

    public AuthData validateAuthToken(String authToken) throws DataAccessException {
        return validateAuthToken(authToken, database);
    }
}
