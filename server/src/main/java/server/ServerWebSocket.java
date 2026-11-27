package server;

import io.javalin.websocket.*;
import service.InGameLogicService;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class ServerWebSocket {
    private final Set<WsContext> clients = ConcurrentHashMap.newKeySet();
    private final InGameLogicService inGameService;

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
        clients.add(context);

    }

    private void message(WsMessageContext context) {
        System.out.println("Got message:\n" + context.message());
    }

    private void disconnect(WsCloseContext context) {
        clients.remove(context);
    }

    private void error(WsErrorContext context) {

    }
}
