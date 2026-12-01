package server;

import com.google.gson.Gson;
import dataaccess.DataAccessException;
import io.javalin.websocket.*;
import model.AuthData;
import service.InGameLogicService;
import service.InvalidAuthToken;
import websocket.commands.UserGameCommand;
import websocket.messages.ServerMessage;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class ServerWebSocket {
    private final Map<String, WsContext> clients = new ConcurrentHashMap<>();
    private final InGameLogicService inGameService;
    private static final Gson gson = new Gson();

    public ServerWebSocket(InGameLogicService gameLogic) {
        this.inGameService = gameLogic;
    }

    public void setupWebSocket(WsConfig wsConfig) {
        wsConfig.onConnect(this::connect);
        wsConfig.onMessage(this::message);
        wsConfig.onClose(this::disconnect);
        wsConfig.onError(this::error);
    }

    private void connect(WsConnectContext context) {
        context.enableAutomaticPings();
    }

    private void message(WsMessageContext context) {
        UserGameCommand command = gson.fromJson(context.message(), UserGameCommand.class);
        AuthData authData;
        try {authData = inGameService.validateAuthToken(command.getAuthToken());}
        catch (DataAccessException e) {
            sendError(context, "Unable to access database");
            return;
        } catch (InvalidAuthToken e) {
            sendError(context, "Invalid Auth Token");
            return;
        }
        clients.put(authData.username(), context);
        inGameService.userCommand(command, authData.username());
    }

    private void disconnect(WsCloseContext context) {

    }

    private void error(WsErrorContext context) {

    }

    public void sendError(String username, String error) {
        clients.get(username).send(gson.toJson(new ServerMessage(ServerMessage.ServerMessageType.ERROR, "Error: " + error)));
    }

    public void sendError(WsContext context, String error) {
        context.send(gson.toJson(new ServerMessage(ServerMessage.ServerMessageType.ERROR, "Error: " + error)));
    }

    public void sendServerMessage(ServerMessage message, String username) {
        clients.get(username).send(gson.toJson(message));
    }
}
