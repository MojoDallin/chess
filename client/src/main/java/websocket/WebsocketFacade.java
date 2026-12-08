package websocket;

import client.ChessClient;
import com.google.gson.Gson;
import exceptions.ResponseException;
import jakarta.websocket.*;
import server.ServerFacade;
import websocket.commands.MakeMoveCommand;
import websocket.commands.UserGameCommand;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import websocket.messages.ServerMessage;
import static ui.EscapeSequences.*;

import java.net.URI;

public class WebsocketFacade extends Endpoint
{
    private final Session session;
    private ChessClient client;
    private final ServerFacade server;

    public WebsocketFacade(ServerFacade server, String url) throws ResponseException
    {
        try
        {
            url = url.replace("http", "ws");
            URI uri = new URI(url + "/ws");
            session = ContainerProvider.getWebSocketContainer().connectToServer(this, uri);
            this.server = server;
            session.addMessageHandler(String.class, this::idk);

        } catch (Exception ex)
        {
            throw new ResponseException(500, "Websocket Error: " + ex.getMessage());
        }
    }

    private void idk(String message)
    {
        ServerMessage msg = new Gson().fromJson(message, ServerMessage.class);
        switch(msg.getServerMessageType())
        {
            case NOTIFICATION -> notification(message);
            case LOAD_GAME -> loadGame(message);
            case ERROR -> error(message);
        }
        client.printPrompt();
    }

    public void setChessClient(ChessClient client)
    {
        this.client = client;
    }

    @Override // needs to be overridden, but unneeded
    public void onOpen(Session session, EndpointConfig endpointConfig) {}

    public void notification(String json)
    {
        NotificationMessage message = new Gson().fromJson(json, NotificationMessage.class);
        System.out.println(message.getMessage());
    }

    public void error(String json)
    {
        ErrorMessage message = new Gson().fromJson(json, ErrorMessage.class);
        System.out.println(SET_TEXT_COLOR_RED + message.getErrorMessage() + RESET_TEXT_COLOR);
    }

    public void loadGame(String json)
    {
        LoadGameMessage message = new Gson().fromJson(json, LoadGameMessage.class);
        try {
            client.redrawBoard(message.getGame() - 1, null);
        } catch (Exception ex)
        {
            throw new RuntimeException(ex.getMessage());
        }
    }

    public void pingPong() throws ResponseException
    {
        try
        {
            session.getBasicRemote().sendText("Pong!");
        } catch (Exception ex)
        {
            throw new ResponseException(500, "Websocket Error: " + ex.getMessage());
        }
    }

    public void send(UserGameCommand command) throws ResponseException
    {
        try
        {
            session.getBasicRemote().sendText(new Gson().toJson(command));
        } catch (Exception ex)
        {
            throw new ResponseException(500, "Websocket Error: " + ex.getMessage());
        }
    }
}
