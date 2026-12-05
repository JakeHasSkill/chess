package client;

import com.google.gson.Gson;
import jakarta.websocket.Decoder;
import jakarta.websocket.EndpointConfig;
import websocket.messages.ServerMessage;

public class ServerMessageDecoder implements Decoder.Text<ServerMessage> {
    private static final Gson gson = new Gson();


    @Override
    public ServerMessage decode(String s){
        return gson.fromJson(s, ServerMessage.class);
    }

    @Override
    public boolean willDecode(String s) {
        return s != null && s.trim().startsWith("{");
    }

    @Override
    public void init(EndpointConfig config) {
        Text.super.init(config);
    }

    @Override
    public void destroy() {
        Text.super.destroy();
    }
}
