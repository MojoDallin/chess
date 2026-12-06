package websocket;

import com.google.gson.Gson;
import exceptions.ResponseException;
import jakarta.websocket.*;
import websocket.commands.MakeMoveCommand;
import websocket.commands.UserGameCommand;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import websocket.messages.ServerMessage;

import java.net.URI;

public class WebsocketFacade extends Endpoint
{
    Session session;
    NotificationManager notificationManager;

    public WebsocketFacade(String url, NotificationManager notifier) throws ResponseException
    {
        try
        {
            url = url.replace("http", "ws");
            URI uri = new URI(url + "/ws");
            session = ContainerProvider.getWebSocketContainer().connectToServer(this, uri);
            notificationManager = notifier;

            session.addMessageHandler(String.class, message -> {
                // to do
                ServerMessage msg = new Gson().fromJson(message, ServerMessage.class);
                switch(msg.getServerMessageType())
                {
                    case NOTIFICATION -> notification(message);
                    case LOAD_GAME -> loadGame(message);
                }
            });

        } catch (Exception ex)
        {
            throw new ResponseException(500, "Websocket Error: " + ex.getMessage());
        }
    }

    @Override // needs to be overridden, but unneeded
    public void onOpen(Session session, EndpointConfig endpointConfig) {}

    public void notification(String json)
    {
        NotificationMessage message = new Gson().fromJson(json, NotificationMessage.class);
        System.out.println(message.getMessage());
    }

    public void loadGame(String json)
    {
        LoadGameMessage message = new Gson().fromJson(json, LoadGameMessage.class);
        System.out.println("game" + message.getGame());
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

    public void connectUser(UserGameCommand command) throws ResponseException
    {
        try
        {
            session.getBasicRemote().sendText(new Gson().toJson(command));
        } catch (Exception ex)
        {
            throw new ResponseException(500, "Websocket Error: " + ex.getMessage());
        }
    }

    public void makeMove(MakeMoveCommand command) throws ResponseException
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
