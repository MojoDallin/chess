package websocket;

import org.eclipse.jetty.websocket.api.Session;

import java.io.IOException;
import java.util.Objects;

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

    @Override
    public boolean equals(Object o)
    {
        if (o == null || getClass() != o.getClass())
        {
            return false;
        }
        SessionConnection that = (SessionConnection) o;
        return Objects.equals(session, that.session);
    }

    @Override
    public int hashCode()
    {
        return Objects.hashCode(session);
    }
}
