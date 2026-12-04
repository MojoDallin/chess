package websocket;

import client.NotificationManager;
import com.google.gson.Gson;
import exceptions.ResponseException;
import jakarta.websocket.*;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Objects;

public class WebsocketFacade extends Endpoint
{
    Session session;

    public WebsocketFacade(String url, NotificationManager notifier) throws ResponseException
    {
        try
        {
            url = url.replace("http", "ws");
            URI uri = new URI(url + "/ws");
            session = ContainerProvider.getWebSocketContainer().connectToServer(this, uri);

            session.addMessageHandler(String.class, message -> {
                // to do
                notifier.notifyUser(message);
            });

        } catch (Exception ex)
        {
            throw new ResponseException(500, "Websocket Error: " + ex.getMessage());
        }
    }

    @Override // needs to be overridden, but unneeded
    public void onOpen(Session session, EndpointConfig endpointConfig) {}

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
}
