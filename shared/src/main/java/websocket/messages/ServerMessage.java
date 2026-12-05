package websocket.messages;

import model.GameData;

import java.util.Objects;

/**
 * Represents a Message the server can send through a WebSocket
 * <p>
 * Note: You can add to this class, but you should not alter the existing
 * methods.
 */
public class ServerMessage {
    public final ServerMessageType serverMessageType;
    public final String message;
    public final String errorMessage; /* The tests search for this variable name when looking for an error instead of
    just "message". It is already obvious it is an error message because of ServerMessageType. */
    public final GameData game;

    public enum ServerMessageType {
        LOAD_GAME,
        ERROR,
        NOTIFICATION
    }

    public ServerMessage(ServerMessageType type) {
        this.serverMessageType = type;
        this.message = null;
        this.game = null;
        this.errorMessage = null;
    }

    public ServerMessage(ServerMessageType type, String message) {
        this.serverMessageType = type;
        if (type == ServerMessageType.ERROR) {
            this.errorMessage = message;
            this.message = null;
        } else {
            this.errorMessage = null;
            this.message = message;
        }
        this.game = null;
    }

    public ServerMessage(ServerMessageType type, GameData gameData) {
        this.serverMessageType = type;
        this.message = null;
        this.errorMessage = null;
        this.game = gameData;
    }

    public ServerMessageType getServerMessageType() {
        return this.serverMessageType;
    }

    public String getMessage() {
        if (serverMessageType == ServerMessageType.ERROR) {
            return errorMessage;
        }
        return message;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ServerMessage that)) {
            return false;
        }
        return getServerMessageType() == that.getServerMessageType();
    }

    @Override
    public int hashCode() {
        return Objects.hash(getServerMessageType());
    }
}
