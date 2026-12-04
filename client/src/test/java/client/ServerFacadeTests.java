package client;

import chess.ChessGame;
import exceptions.ResponseException;
import model.GameData;
import model.JoinData;
import org.junit.jupiter.api.*;
import requests.LogoutRequest;
import requests.RegisterRequest;
import results.LoginResult;
import server.Server;
import server.ServerFacade;
import websocket.NotificationManager;

import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

public class ServerFacadeTests {

    private static Server server;
    private static ServerFacade facade;

    @BeforeAll
    public static void init() throws ResponseException {
        server = new Server();
        var port = server.run(0);
        System.out.println("Started test HTTP server on " + port);
        facade = new ServerFacade(port, new NotificationManager());
    }

    @BeforeEach
    void clear() throws ResponseException
    {
        facade.deleteAllData();
    }

    @AfterAll
    static void stopServer() {
        server.stop();
    }

    @Test
    public void sampleTest() {
        assertTrue(true);
    }

    @Test
    void registerUser() throws ResponseException
    {
        LoginResult result = facade.registerUser(new RegisterRequest("username", "password", "email"));
        assertThrows(ResponseException.class, () -> facade.registerUser(new RegisterRequest("username", "password", "email")));
        assertThrows(ResponseException.class, () -> facade.registerUser(new RegisterRequest("username2", null, null)));
        assertTrue(result.authToken().length() > 10);
    }

    @Test
    void logoutUser() throws ResponseException
    {
        LoginResult result = facade.registerUser(new RegisterRequest("username", "password", "email"));
        boolean wasLoggedOut = facade.logoutUser(new LogoutRequest(result.authToken()));
        assertTrue(wasLoggedOut);
        assertThrows(ResponseException.class, () -> facade.logoutUser(new LogoutRequest(result.authToken())));
    }

    @Test
    void createGame() throws ResponseException
    {
        LoginResult result = facade.registerUser(new RegisterRequest("username", "password", "email"));
        int id = facade.createGame(new GameData(99, "whiteUsername", "blackUsername", "name", new ChessGame()), result.authToken());
        assertThrows(ResponseException.class, () -> facade.createGame(new GameData(98, null, null, null, null), result.authToken()));
        assertEquals(1, id);
        assertEquals(1, facade.listGames(result.authToken()).size());
    }

    @Test
    void listGames() throws ResponseException
    {
        LoginResult result = facade.registerUser(new RegisterRequest("username", "password", "email"));
        facade.createGame(new GameData(99, "whiteUsername", "blackUsername", "name", new ChessGame()), result.authToken());
        ArrayList<GameData> games = facade.listGames(result.authToken());
        assertEquals(1, games.size());
        facade.createGame(new GameData(99, "whiteUsername2", "blackUsername2", "name2", new ChessGame()), result.authToken());
        games = facade.listGames(result.authToken());
        assertEquals(2, games.size());
        assertThrows(ResponseException.class, () -> facade.createGame(new GameData(97, null, null, null, null), result.authToken()));
        games = facade.listGames(result.authToken());
        assertEquals(2, games.size());
    }

    @Test
    void joinGame() throws ResponseException
    {
        LoginResult result = facade.registerUser(new RegisterRequest("username", "password", "email"));
        LoginResult result2 = facade.registerUser(new RegisterRequest("blackUsername", "password", "email"));
        facade.createGame(new GameData(99, "whiteUsername", null, "name", new ChessGame()), result.authToken());
        ArrayList<GameData> allGames = facade.listGames(result.authToken());
        assertNull(allGames.getFirst().blackUsername());
        facade.joinGame(new JoinData("BLACK", 1), result2.authToken());
        allGames = facade.listGames(result.authToken());
        assertEquals("blackUsername", allGames.getFirst().blackUsername());
        assertThrows(ResponseException.class, () -> facade.joinGame(new JoinData("BLACK", 1), result.authToken()));
        assertThrows(ResponseException.class, () -> facade.joinGame(new JoinData("WHITE", 1), result.authToken()));
    }

}
