package websocket;

import org.eclipse.jetty.websocket.api.Session;

import java.io.IOException;

public class SessionConnection
{
    private final Session session;

    public SessionConnection(Session newSession)
    {
        session = newSession;
    }

    public boolean isOpen() { return session.isOpen(); }

    public void sendMessage(String message) throws IOException
    {
        synchronized (session)
        {
            session.getRemote().sendString(message);
        }
    }
}
