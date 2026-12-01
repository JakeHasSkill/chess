package server;

import com.google.gson.Gson;
import dataaccess.DataAccess;
import dataaccess.DataAccessException;
import dataaccess.MemoryDataAccess;
import dataaccess.sql.MariaDBDataAccess;
import io.javalin.*;
import io.javalin.http.Context;
import model.*;
import service.*;

import java.util.ArrayList;

public class Server {

    private final Javalin javalin;
    private final PreGameLogicService preGameLogicService;
    private final ServerWebSocket webSocket;

    public Server() {
        DataAccess database;
        try {
            database = new MariaDBDataAccess();
        }
        catch (DataAccessException e) {
            database = new MemoryDataAccess();
            System.err.println("Creating SQL Database Access failed, falling back to in-memory database");
        }
        this.preGameLogicService = new PreGameLogicService(database);
        InGameLogicService inGameLogicService =new InGameLogicService(database);
        this.webSocket = new ServerWebSocket(inGameLogicService);
        inGameLogicService.setServerWebSocket(this.webSocket);

        javalin = Javalin.create(config -> config.staticFiles.add("web"));

        // Register your endpoints and exception handlers here.
        javalin.post("/user", this::register);
        javalin.delete("/db", this::clearEntireDatabase);
        javalin.post("/session", this::login);
        javalin.delete("/session", this::logout);
        javalin.get("/game", this::listGames);
        javalin.post("/game", this::createGame);
        javalin.put("/game", this::joinGame);

        javalin.ws("/ws", webSocket::setupWebSocket);
    }

    public int run(int desiredPort) {
        javalin.start(desiredPort);
        return javalin.port();
    }

    public void stop() {
        javalin.stop();
    }

    private void register(Context context) {
        Gson gson = new Gson();
        UserData userData = gson.fromJson(context.body(), UserData.class);
        try {
            AuthData authData = preGameLogicService.registerUser(userData);
            context.status(200); // This would be better as 201 created
            context.result("{\"username\":\"" + authData.username() + "\",\"authToken\": \"" + authData.authToken() + "\"}");
        } catch (AlreadyTakenException e) {
            context.status(403); // This would be better as 409 conflict
            context.result("{\"message\": \"Error: " + e.getMessage() + "\"}");
        } catch (InvalidRequestException e) {
            context.status(400);
            context.result("{\"message\": \"Error: " + e.getMessage() + "\"}");
        } catch (DataAccessException e) {
            context.status(500);
            context.result("{\"message\": \"Error: " + e.getMessage() + "\"}");
        }
    }

    private void login(Context context) {
        Gson gson = new Gson();
        LoginData loginData = gson.fromJson(context.body(), LoginData.class);
        try {
            AuthData authData = preGameLogicService.login(loginData);
            context.status(200);
            context.result("{\"username\":\"" + authData.username() + "\",\"authToken\": \"" + authData.authToken() + "\"}");
        } catch (InvalidLoginException e) {
            context.status(401);
            context.result("{\"message\": \"Error: " + e.getMessage() + "\"}");
        } catch (InvalidRequestException e) {
            context.status(400);
            context.result("{\"message\": \"Error: " + e.getMessage() + "\"}");
        } catch (DataAccessException e) {
            context.status(500);
            context.result("{\"message\": \"Error: " + e.getMessage() + "\"}");
        }
    }

    private void logout(Context context) {
        String authToken = context.header("authorization");
        try {
            preGameLogicService.logout(authToken);
            context.status(200);
        } catch (InvalidAuthToken e) {
            context.status(401);
            context.result("{\"message\": \"Error: " + e.getMessage() + "\"}");
        } catch (DataAccessException e) {
            context.status(500);
            context.result("{\"message\": \"Error: " + e.getMessage() + "\"}");
        }
    }

    private void listGames(Context context) {
        Gson gson = new Gson();
        String authToken = context.header("authorization");
        try {
            ArrayList<GameData> gameDataList = preGameLogicService.listGames(authToken);
            context.status(200);
            String gameDataString = gson.toJson(gameDataList);
            context.result("{\"games\":" + gameDataString + "}");
        } catch (InvalidAuthToken e) {
            context.status(401);
            context.result("{\"message\": \"Error: " + e.getMessage() + "\"}");
        } catch (DataAccessException e) {
            context.status(500);
            context.result("{\"message\": \"Error: " + e.getMessage() + "\"}");
        }
    }

    private void createGame(Context context) {
        Gson gson = new Gson();
        GameData gameData = gson.fromJson(context.body(), GameData.class);
        String authToken = context.header("authorization");
        try {
            context.result("{\"gameID\":\"" + preGameLogicService.createGame(gameData, authToken) + "\"}");
            context.status(200);
        } catch (InvalidAuthToken e) {
            context.status(401);
            context.result("{\"message\": \"Error: " + e.getMessage() + "\"}");
        } catch (InvalidRequestException e) {
            context.status(400);
            context.result("{\"message\": \"Error: " + e.getMessage() + "\"}");
        } catch (DataAccessException e) {
            context.status(500);
            context.result("{\"message\": \"Error: " + e.getMessage() + "\"}");
        }
    }

    private void joinGame(Context context) {
        Gson gson = new Gson();
        JoinData joinData = gson.fromJson(context.body(), JoinData.class);
        String authToken = context.header("authorization");
        try {
            preGameLogicService.joinGame(joinData, authToken);
            context.status(200);
        } catch (InvalidRequestException e) {
            context.status(400);
            context.result("{\"message\": \"Error: " + e.getMessage() + "\"}");
        } catch (InvalidAuthToken e) {
            context.status(401);
            context.result("{\"message\": \"Error: " + e.getMessage() + "\"}");
        } catch (AlreadyTakenException e) {
            context.status(403);
            context.result("{\"message\": \"Error: " + e.getMessage() + "\"}");
        } catch (DataAccessException e) {
            context.status(500);
            context.result("{\"message\": \"Error: " + e.getMessage() + "\"}");
        }
    }

    private void clearEntireDatabase(Context context) {
        try {
            preGameLogicService.clearEntireDatabase();
            context.status(200);
        } catch (DataAccessException e) {
            context.status(500);
            context.result("{\"message\": \"Error: " + e.getMessage() + "\"}");
        }
    }
}
