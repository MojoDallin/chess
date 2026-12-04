package websocket.commands;

import chess.ChessMove;

public class MakeMoveCommand extends UserGameCommand
{
    private final ChessMove chessMove;

    public MakeMoveCommand(CommandType commandType, String authToken, Integer gameID, ChessMove move)
    {
        super(commandType, authToken, gameID);
        chessMove = move;
    }

    public ChessMove getChessMove() { return chessMove; }
}
