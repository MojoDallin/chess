package websocket;

import com.google.gson.Gson;
import exceptions.ResponseException;
import jakarta.websocket.*;
import java.net.URI;
import java.net.URISyntaxException;

public class WebsocketFacade extends Endpoint
{
    @Override // needs to be overridden, but unneeded
    public void onOpen(Session session, EndpointConfig endpointConfig) {}
}
