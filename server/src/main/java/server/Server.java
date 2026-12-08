package server;

import chess.ChessGame;
import chess.InvalidMoveException;
import dataaccess.DataAccess;
import dataaccess.MemoryDataAccess;
import dataaccess.sql.MySqlDataAccess;
import exceptions.ResponseException;
import io.javalin.*;
import io.javalin.http.Context;
import com.google.gson.Gson;
import io.javalin.websocket.WsMessageContext;
import model.GameData;
import model.JoinData;
import model.UserData;
import requests.JoinRequest;
import requests.LoginRequest;
import requests.LogoutRequest;
import requests.RegisterRequest;
import results.LoginResult;
import service.GameService;
import service.UserService;
import session.SessionConnection;
import session.SessionMapper;
import websocket.commands.MakeMoveCommand;
import websocket.commands.UserGameCommand;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.ServerMessage;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public class Server {

    private final Javalin javalin;
    private final UserService userService;
    private final GameService gameService;
    private final SessionMapper mapper;

    public Server() {
        javalin = Javalin.create(config -> config.staticFiles.add("web"));
        // Register your endpoints and exception handlers here.
        javalin.post("/user", this::register);
        javalin.post("/session", this::login);
        javalin.delete("/db", this::clearData);
        javalin.delete("/session", this::logout);
        javalin.get("/game", this::listGames);
        javalin.post("/game", this::createGame);
        javalin.put("/game", this::joinGame);
        javalin.ws("/ws", ws -> {
            ws.onConnect(ctx -> {ctx.enableAutomaticPings(); System.out.println("WebSocket connected!");});
            ws.onMessage(this::handleMessage);
            ws.onClose(ctx -> System.out.println("WebSocket closed."));
        });

        javalin.exception(ResponseException.class, this::handleException);

        DataAccess access = new MemoryDataAccess();
        try {
            access = new MySqlDataAccess();
        } catch (ResponseException ex)
        {
            System.out.println("Unable to start MySQL server, using memory server instead: " + ex.getMessage());
        }
        this.userService = new UserService(access);
        this.gameService = new GameService(access);
        this.mapper = new SessionMapper();
    }

    private void handleMessage(WsMessageContext ctx) throws IOException, ResponseException
    {
        if(Objects.equals(ctx.message(), "Pong!"))
        {
            ctx.send("Pong!");
            return;
        }
        String message = ctx.message();
        UserGameCommand command = new Gson().fromJson(message, UserGameCommand.class);
        SessionConnection sessionConnection = new SessionConnection(ctx.session);
        try {
            switch (command.getCommandType()) {
                case CONNECT -> connectUser(command, sessionConnection);
                case MAKE_MOVE -> makeMove(new Gson().fromJson(message, MakeMoveCommand.class), sessionConnection);
                case RESIGN -> resign(command, sessionConnection);
                case LEAVE -> leave(command, sessionConnection);
            }
        } catch (Exception ex)
        {
            ErrorMessage error = new ErrorMessage(ServerMessage.ServerMessageType.ERROR, ex.getMessage());
            sessionConnection.sendMessage(new Gson().toJson(error));
        }
    }

    private void connectUser(UserGameCommand command, SessionConnection sessionConnection) throws IOException, ResponseException
    {
        if(validAuthData(command.getAuthToken(), sessionConnection) && validGameID(command.getAuthToken(), command.getGameID(), sessionConnection))
        {
            LoadGameMessage message = new LoadGameMessage(ServerMessage.ServerMessageType.LOAD_GAME, command.getGameID());
            GameData data = gameService.getGames(command.getAuthToken()).get(command.getGameID());
            String username = userService.findUsernameByAuthToken(command.getAuthToken());
            if(data.whiteUsername() != null && data.whiteUsername().equals(username))
            {
                mapper.broadcastMessage(sessionConnection, command.getGameID() + 1, username + " has joined as white!");
            }
            else if(data.blackUsername() != null && data.blackUsername().equals(username))
            {
                mapper.broadcastMessage(sessionConnection, command.getGameID() + 1, username + " has joined the game as black!");
            }
            else
            {
                mapper.broadcastMessage(sessionConnection, command.getGameID() + 1, username + " has begun observing the game!");
            }
            mapper.addObserver(command.getGameID() + 1, sessionConnection);
            sessionConnection.sendMessage(new Gson().toJson(message));
        }
    }

    private void makeMove(MakeMoveCommand command, SessionConnection sessionConnection) throws IOException, ResponseException
    {
        GameData data = gameService.getGames(command.getAuthToken()).get(command.getGameID());
        String username = userService.findUsernameByAuthToken(command.getAuthToken());
        boolean whiteUser = data.whiteUsername() != null && data.whiteUsername().equals(username);
        boolean blackUser = data.blackUsername() != null && data.blackUsername().equals(username);
        if(whiteUser || blackUser)
        {
            char[] letters = {'a', 'b', 'c', 'd', 'e', 'f', 'g', 'h'};
            if(data.game() == null)
            {
                data = new GameData(data.gameID(), data.whiteUsername(), data.blackUsername(), data.gameName(), new ChessGame());
            }
            if(data.game().gameOver())
            {
                ErrorMessage notif = new ErrorMessage(ServerMessage.ServerMessageType.ERROR, "The game is over!");
                sessionConnection.sendMessage(new Gson().toJson(notif));
                return;
            }
            ErrorMessage wrongTurn = new ErrorMessage(ServerMessage.ServerMessageType.ERROR, "It is not your turn!");
            if(whiteUser && data.game().getTeamTurn() == ChessGame.TeamColor.BLACK)
            {
                sessionConnection.sendMessage(new Gson().toJson(wrongTurn));
                return;
            }
            if(data.blackUsername() != null && data.blackUsername().equals(username))
            {
                if(data.game().getTeamTurn() == ChessGame.TeamColor.WHITE)
                {
                    sessionConnection.sendMessage(new Gson().toJson(wrongTurn));
                    return;
                }
            }
            try
            {
                String message = data.game().getTeamTurn().toString() + " player " + username;
                message += " moved piece at position ";
                message += new String(letters).charAt(command.getChessMove().getStartPosition().getColumn() - 1) + "-";
                message += command.getChessMove().getStartPosition().getRow() + " to new position ";
                message += new String(letters).charAt(command.getChessMove().getEndPosition().getColumn() - 1) + "-";
                message += command.getChessMove().getEndPosition().getRow();
                data.game().makeMove(command.getChessMove());
                mapper.broadcastMessage(sessionConnection, data.gameID() + 1, message);
                if(data.game().isInCheck(ChessGame.TeamColor.WHITE) || data.game().isInCheck(ChessGame.TeamColor.BLACK))
                {
                    boolean whiteInCheck = data.game().isInCheck(ChessGame.TeamColor.WHITE);
                    String check = whiteInCheck ? "White" : "Black";
                    check += " has been put in check!";
                    if(data.game().isInCheckmate(ChessGame.TeamColor.WHITE) || data.game().isInCheckmate(ChessGame.TeamColor.BLACK))
                    {
                        check = check.substring(0, check.length() - 1) + "mate!";
                        data.game().setWinner(whiteInCheck ? ChessGame.TeamColor.BLACK : ChessGame.TeamColor.WHITE);
                        data.game().setGameOverStatus(true);
                    }
                    mapper.broadcastMessage(null, data.gameID() + 1, check);
                }
                if(data.game().isInStalemate(ChessGame.TeamColor.WHITE) || data.game().isInStalemate(ChessGame.TeamColor.BLACK))
                {
                    data.game().setGameOverStatus(true);
                    mapper.broadcastMessage(null, data.gameID() + 1, "The game is in stalemate!");
                }
                gameService.updateGame(data.gameID(), data, command.getAuthToken());
                mapper.redrawBoardForAll(data.gameID() + 1);
            } catch (InvalidMoveException ex)
            {
                sessionConnection.sendMessage(new Gson().toJson(new ErrorMessage(ServerMessage.ServerMessageType.ERROR, "Invalid move!")));
            }
        }
        else
        {
            ErrorMessage notAPlayer = new ErrorMessage(ServerMessage.ServerMessageType.ERROR, "You are not a player in this game!");
            sessionConnection.sendMessage(new Gson().toJson(notAPlayer));
        }
    }

    private void resign(UserGameCommand command, SessionConnection sessionConnection) throws IOException, ResponseException
    {
        GameData data = gameService.getGames(command.getAuthToken()).get(command.getGameID());
        String username = userService.findUsernameByAuthToken(command.getAuthToken());
        if(data.whiteUsername().equals(username) || data.blackUsername().equals(username))
        {
            ChessGame.TeamColor resigner = data.whiteUsername().equals(username) ? ChessGame.TeamColor.WHITE : ChessGame.TeamColor.BLACK;
            if (data.game() == null)
            {
                data = new GameData(data.gameID(), data.whiteUsername(), data.blackUsername(), data.gameName(), new ChessGame());
            }
            if(data.game().gameOver())
            {
                ErrorMessage gameIsOver = new ErrorMessage(ServerMessage.ServerMessageType.ERROR, "The game is over!");
                sessionConnection.sendMessage(new Gson().toJson(gameIsOver));
                return;
            }
            data.game().setWinner(resigner == ChessGame.TeamColor.BLACK ? ChessGame.TeamColor.WHITE : ChessGame.TeamColor.BLACK);
            data.game().setGameOverStatus(true);
            gameService.updateGame(data.gameID(), data, command.getAuthToken());
            mapper.broadcastMessage(null, command.getGameID() + 1, resigner + " has resigned the game.");
            return;
        }
        ErrorMessage isObserver = new ErrorMessage(ServerMessage.ServerMessageType.ERROR, "You are not a part of this game!");
        sessionConnection.sendMessage(new Gson().toJson(isObserver));
    }

    private void leave(UserGameCommand command, SessionConnection sessionConnection) throws IOException, ResponseException
    {
        GameData data = gameService.getGames(command.getAuthToken()).get(command.getGameID());
        String username = userService.findUsernameByAuthToken(command.getAuthToken());
        boolean playerChanged = false;
        if(data.game() == null)
        {
            data = new GameData(data.gameID(), data.whiteUsername(), data.blackUsername(), data.gameName(), new ChessGame());
        }
        if(data.whiteUsername() != null && data.whiteUsername().equals(username))
        {
            data = new GameData(data.gameID(), null, data.blackUsername(), data.gameName(), data.game());
            playerChanged = true;
        }
        if(data.blackUsername() != null && data.blackUsername().equals(username))
        {
            data = new GameData(data.gameID(), data.whiteUsername(), null, data.gameName(), data.game());
            playerChanged = true;
        }
        if(playerChanged)
        {
            gameService.updateGame(data.gameID(), data, command.getAuthToken());
        }

        mapper.removeObserver(data.gameID(), sessionConnection);
        mapper.broadcastMessage(sessionConnection, data.gameID() + 1, username + (playerChanged ? " (player)" : " (observer)") + " has left.");
    }

    public int run(int desiredPort) {
        javalin.start(desiredPort);
        return javalin.port();
    }

    public void stop() {
        javalin.stop();
    }

    private void register(Context ctx) throws ResponseException
    {
        UserData newUser = new Gson().fromJson(ctx.body(), UserData.class);
        LoginResult result = userService.registerUser(new RegisterRequest(newUser.username(), newUser.password(), newUser.email()));
        login(ctx); // login automatically after registering
    }

    private void login(Context ctx) throws ResponseException
    {
        UserData user = new Gson().fromJson(ctx.body(), UserData.class);
        LoginResult result = userService.loginUser(new LoginRequest(user.username(), user.password()));
        ctx.status(200);
        ctx.result(new Gson().toJson(Map.of("authToken", result.authToken(), "username", result.username())));
    }

    private void logout(Context ctx) throws ResponseException
    {
        String token = ctx.header("authorization");
        userService.logoutUser(new LogoutRequest(ctx.header("authorization")));
        ctx.status(200);
    }

    private void clearData(Context ctx) throws ResponseException
    {
        userService.deleteUserData();
        gameService.deleteGameData();
        ctx.status(200);
    }

    private void createGame(Context ctx) throws ResponseException
    {
        GameData gameData = new Gson().fromJson(ctx.body(), GameData.class);
        String token = ctx.header("authorization");
        int id = gameService.createGame(gameData, token);
        ctx.status(200);
        ctx.result(new Gson().toJson(Map.of("gameID", id)));
    }

    private void joinGame(Context ctx) throws ResponseException
    {
        JoinData joinData = new Gson().fromJson(ctx.body(), JoinData.class);
        String token = ctx.header("authorization");
        gameService.joinGame(new JoinRequest(joinData), token);
    }

    private void listGames(Context ctx) throws ResponseException
    {
        String token = ctx.header("authorization");
        HashMap<Integer, GameData> games = gameService.getGames(token);
        ctx.status(200);
        ctx.result(new Gson().toJson(Map.of("games", games.values())));
    }

    private boolean validAuthData(String authToken, SessionConnection session) throws IOException
    {
        boolean valid = userService.validToken(authToken);
        if(!valid)
        {
            session.sendMessage(new Gson().toJson(new ErrorMessage(ServerMessage.ServerMessageType.ERROR, "Error: Unauthorized")));
        }
        return valid;
    }

    private boolean validGameID(String authToken, int gameId, SessionConnection session) throws IOException
    {
        boolean valid = false;
        try
        {
            valid = gameService.getGames(authToken).size() >= gameId;
            if (!valid)
            {
                ErrorMessage invalidGame = new ErrorMessage(ServerMessage.ServerMessageType.ERROR, "Error: Game " + gameId + " does not exist!");
                session.sendMessage(new Gson().toJson(invalidGame));
            }
        } catch (Exception ex)
        {
            session.sendMessage(new Gson().toJson(new ErrorMessage(ServerMessage.ServerMessageType.ERROR, "Error: " + ex.getMessage())));
        }
        return valid;
    }

    private void handleException(ResponseException exception, Context ctx)
    {
        ctx.status(exception.id());
        ctx.result(exception.toJson());
    }
}
