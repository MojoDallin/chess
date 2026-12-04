package websocket.messages;

public class LoadGameMessage extends  ServerMessage
{
    private final int game;

    public LoadGameMessage(ServerMessageType type, int id)
    {
        super(type);
        game = id;
    }

    public int getGame() { return game; }
}
