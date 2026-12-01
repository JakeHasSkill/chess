package service;

import chess.ChessGame;
import dataaccess.DataAccess;
import dataaccess.DataAccessException;
import model.AuthData;
import model.GameData;
import server.ServerWebSocket;
import websocket.commands.UserGameCommand;
import websocket.messages.ServerMessage;

public class InGameLogicService {
    private final DataAccess database;
    private ServerWebSocket serverWebSocket;

    public InGameLogicService(DataAccess databaseReference) {
        this.database = databaseReference;
    }

    public void setServerWebSocket(ServerWebSocket serverWebSocket) {
        this.serverWebSocket = serverWebSocket;
    }

    public void userCommand(UserGameCommand command, String username) {
        switch (command.getCommandType()) {
            case CONNECT -> userConnect(command, username);
            case MAKE_MOVE -> {}
            case RESIGN -> {}
            case LEAVE -> {}
        }
    }

    private void userConnect(UserGameCommand command, String username) {
        GameData gameData;
        try {gameData = database.getGameData(command.getGameID());}
        catch (DataAccessException e) {
            serverWebSocket.sendError(username, "Unable to access database");
            return;
        }
        serverWebSocket.sendServerMessage(new ServerMessage(ServerMessage.ServerMessageType.LOAD_GAME, gameData), username);
    }

    public AuthData validateAuthToken(String authToken) throws DataAccessException {
        if (authToken == null) {throw new InvalidAuthToken("AuthToken cannot be null");}
        AuthData authData = database.getAuthData(authToken);
        if (authData == null) {throw new InvalidAuthToken("Invalid AuthToken");}
        return authData;
    }
}
