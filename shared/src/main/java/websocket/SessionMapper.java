package websocket;

import com.google.gson.Gson;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import websocket.messages.ServerMessage;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public class SessionMapper
{
    private final HashMap<Integer, List<SessionConnection>> gameObservers = new HashMap<Integer, List<SessionConnection>>();

    public void addObserver(int gameId, SessionConnection sessionConnection)
    {
        gameObservers.computeIfAbsent(gameId, k -> new CopyOnWriteArrayList<>()).add(sessionConnection);
    }

    public void removeObserver(int gameId, SessionConnection sessionConnection)
    {
        gameObservers.get(gameId).remove(sessionConnection);
        if(gameObservers.get(gameId).isEmpty())
        {
            gameObservers.remove(gameId);
        }
    }

    public int getObserverAmount(int gameId) { return gameObservers.get(gameId) == null ? 0 : gameObservers.get(gameId).size(); }

    public void broadcastMessage(SessionConnection exclude, int gameId, String message)
    {
        if(gameObservers.get(gameId) == null)
        {
            return;
        }
        for(SessionConnection sessionConnection : gameObservers.get(gameId))
        {
            if(sessionConnection.equals(exclude))
            {
                continue;
            }
           if(!sessionConnection.isOpen())
           {
               gameObservers.get(gameId).remove(sessionConnection);
               continue;
           }
           try
           {
               sessionConnection.sendMessage(new Gson().toJson(new NotificationMessage(ServerMessage.ServerMessageType.NOTIFICATION, message)));
           } catch (Exception ex)
           {
               gameObservers.get(gameId).remove(sessionConnection);
           }
        }
    }

    public void redrawBoardForAll(int gameId)
    {
        for(SessionConnection sessionConnection : gameObservers.get(gameId))
        {
            if(!sessionConnection.isOpen())
            {
                gameObservers.get(gameId).remove(sessionConnection);
                continue;
            }
            try
            {
                sessionConnection.sendMessage(new Gson().toJson(new LoadGameMessage(ServerMessage.ServerMessageType.LOAD_GAME, gameId)));
            } catch (Exception ex)
            {
                gameObservers.get(gameId).remove(sessionConnection);
            }
        }
    }
}
