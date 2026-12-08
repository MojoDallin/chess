package client;

import chess.*;
import exceptions.ResponseException;
import model.GameData;
import model.JoinData;
import requests.*;
import results.*;
import server.ServerFacade;

import java.awt.*;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Scanner;

import static ui.EscapeSequences.*;

public class ChessClient
{

    private final ServerFacade server;
    private State curState = State.SIGNED_OUT;
    private static final String CROWN = "👑";
    private String authToken;
    private Color playerColor = Color.WHITE;
    private int gameId = -1;

    public ChessClient(ServerFacade server)
    {
        this.server = server;
        server.setChessClient(this);
    }

    public void signedOutMenu() throws ResponseException
    {
        System.out.println(CROWN + " CS Chess 240: Signed Out " + CROWN);
        System.out.print(SET_TEXT_COLOR_GREEN);
        printHelp(new String[]{""});
        System.out.print(RESET_TEXT_COLOR);

        Scanner scanner = new Scanner(System.in);
        while(curState != State.QUIT)
        {
            System.out.print(curState + " >>> ");
            try
            {
                System.out.print(SET_TEXT_COLOR_GREEN);
                parseStatement(scanner.nextLine());
                System.out.print(RESET_TEXT_COLOR);
            } catch (Throwable ex)
            {
                System.out.println(SET_TEXT_COLOR_RED + ex.getMessage() + RESET_TEXT_COLOR);
            }
        }
    }

    public void printPrompt()
    {
        System.out.print(RESET_TEXT_COLOR + curState + " >>> " + SET_TEXT_COLOR_GREEN);
    }

    private void parseStatement(String statement) throws ResponseException
    {
        String[] params = statement.split(" ");
        statement = params[0].toLowerCase(); // ignore case
        switch(statement)
        {
            case "legal" -> showLegal(params);
            case "move" -> makeMove(params);
            case "resign" -> resignGame();
            case "observe" -> observeGame(params);
            case "join" -> joinGame(params); // subtract 1 to account for zero-indexing
            case "list" -> listGames(params);
            case "create" -> createGame(params);
            case "logout" -> logoutUser(params);
            case "login" -> loginUser(params);
            case "register" -> registerUser(params);
            case "help" -> printHelp(params);
            case "quit" -> { checkParamAmount(0, params); curState = State.QUIT; }
            case "leave" -> leaveGame();
            case "redraw" -> { checkParamAmount(0, params); redrawBoard(gameId, null); }
            default -> System.out.println("Input '" + statement + "' not recognized! Please try again.");
        }

    }

    private void showLegal(String[] params) throws ResponseException
    {
        if(curState == State.IN_GAME)
        {
            char[] letters = {'a', 'b', 'c', 'd', 'e', 'f', 'g', 'h'};
            checkParamAmount(2, params);
            try
            {
                int col = new String(letters).indexOf(params[1]) + 1;
                ChessPosition position = new ChessPosition(9 - Integer.parseInt(params[2]), col);
                GameData data = server.listGames(authToken).get(gameId);
                Collection<ChessMove> moves = data.game().getBoard().getPiece(position).pieceMoves(data.game().getBoard(), position);
                redrawBoard(gameId, moves);
            } catch (Exception ex)
            {
                throw new ResponseException(500, "Error: invalid row/column");
            }
        }
        else
        {
            System.out.println("You are not in a game!");
        }
    }

    private void makeMove(String[] params) throws ResponseException
    {
        if(curState == State.IN_GAME)
        {
            char[] letters = {'a', 'b', 'c', 'd', 'e', 'f', 'g', 'h'};
            checkParamAmount(4, params);
            try
            {
                int col1 = new String(letters).indexOf(params[1]) + 1;
                int col2 = new String(letters).indexOf(params[3]) + 1;
                ChessPosition start = new ChessPosition(9 - Integer.parseInt(params[2]), col1);
                ChessPosition end = new ChessPosition(9 - Integer.parseInt(params[4]), col2);
                GameData data = server.listGames(authToken).get(gameId);
                ChessPiece pieceMoving = data.game().getBoard().getPiece(start);
                ChessPiece.PieceType promotion = null;
                if(pieceMoving.getPieceType() == ChessPiece.PieceType.PAWN)
                {
                    boolean canPromote = false;
                    String promotionMsg = "Promotion time! Type Q, R, N, B to promote it to either a queen, rook, knight, or bishop: ";
                    if (end.getRow() == 1 && playerColor == Color.BLACK) // black: 1, white: 8
                    {
                        System.out.print(promotionMsg);
                        canPromote = true;
                    } else if (end.getRow() == 8 && playerColor == Color.WHITE)
                    {
                        System.out.println(promotionMsg);
                        canPromote = true;
                    }
                    if(canPromote)
                    {
                        Scanner scanner = new Scanner(System.in);
                        while(promotion == null)
                        {
                            switch(scanner.nextLine().toUpperCase())
                            {
                                case "Q" -> promotion = ChessPiece.PieceType.QUEEN;
                                case "R" -> promotion = ChessPiece.PieceType.ROOK;
                                case "N" -> promotion = ChessPiece.PieceType.KNIGHT;
                                case "B" -> promotion = ChessPiece.PieceType.BISHOP;
                                default -> System.out.println("Input not recognized, please try again!");
                            }
                        }
                    }
                }
                server.makeMove(authToken, gameId + 1, new ChessMove(start, end, promotion));
            } catch (Exception ex)
            {
                throw new ResponseException(500, "Error: invalid row/column");
            }
        }
        else
        {
            throw new ResponseException(500, "Error: not currently in a game");
        }
    }

    private void resignGame() throws ResponseException
    {
        if(curState == State.IN_GAME)
        {
            System.out.println("Do you really want to resign? y if yes, n if no.");
            String option = new Scanner(System.in).nextLine();
            if (option.equalsIgnoreCase("y"))
            {
                server.resignGame(authToken, gameId + 1, playerColor);
            }
        }
        else
        {
            throw new ResponseException(500, "Error: not currently in a game");
        }
    }

    private void leaveGame() throws ResponseException
    {
        if(curState == State.IN_GAME)
        {
            server.leaveGame(authToken, gameId + 1);
            curState = State.LOGGED_IN;
        }
        else
        {
            throw new ResponseException(500, "Error: not currently in a game");
        }
    }

    private void registerUser(String[] params) throws ResponseException
    {
        if(!isLoggedIn())
        {
            checkParamAmount(3, params);
            LoginResult result = server.registerUser(new RegisterRequest(params[1], params[2], params[3]));
            curState = State.LOGGED_IN;
            authToken = result.authToken();
        }
        else
        {
            throw new ResponseException(500, "Error: already logged in");
        }
        System.out.println("Registered and logged in as: " + params[1]);
    }

    private void loginUser(String[] params) throws ResponseException
    {
        if(!isLoggedIn())
        {
            checkParamAmount(2, params);
            LoginResult result = server.loginUser(new LoginRequest(params[1], params[2]));
            curState = State.LOGGED_IN;
            authToken = result.authToken();
        }
        else
        {
            throw new ResponseException(500, "Error: already logged in");
        }
        System.out.println("Logged in as: " + params[1]);
    }

    private void logoutUser(String[] params) throws ResponseException
    {
        if(isLoggedIn())
        {
            checkParamAmount(0, params);
           server.logoutUser(new LogoutRequest(authToken));
           authToken = "";
           curState = State.SIGNED_OUT;
        }
        else
        {
            throw new ResponseException(500, "Error: not logged in");
        }
    }

    private void createGame(String[] params) throws ResponseException
    {
        if(isLoggedIn())
        {
            checkParamAmount(1, params);
            server.createGame(new GameData(99, null, null, params[1], new ChessGame()), authToken);
        }
        else
        {
            throw new ResponseException(500, "Error: not logged in");
        }
    }

    private void listGames(String[] params) throws ResponseException
    {
        if(isLoggedIn())
        {
            checkParamAmount(0, params);
            ArrayList<GameData> allGames = server.listGames(authToken);
            for(int i = 0; i < allGames.size(); i++)
            {
                System.out.print(SET_TEXT_COLOR_BLUE);
                System.out.println((i + 1) + ": " + allGames.get(i));
                System.out.print(RESET_TEXT_COLOR);
            }
        }
        else
        {
            throw new ResponseException(500, "Error: not logged in");
        }
    }

    private void joinGame(String[] params) throws ResponseException
    {
        if(isLoggedIn())
        {
            checkParamAmount(2, params);
            int id;
            try
            {
                id = Integer.parseInt(params[1]);
            }
            catch (Exception ex)
            {
                throw new ResponseException(500, "Error: invalid game ID " + params[1]);
            }
            String color = params[2].toLowerCase(); // ignore case
            if(!Objects.equals(color, "white") && !Objects.equals(color, "black"))
            {
                throw new ResponseException(500, "Error: invalid color " + color);
            }
            if(server.listGames(authToken).size() < id || id < 1)
            {
                throw new ResponseException(500, "Error: game ID out of bounds");
            }
            boolean wasSuccessful = server.joinGame(new JoinData(color.toUpperCase(), id), authToken);
            if(wasSuccessful)
            {
                curState = State.IN_GAME;
                playerColor = color.equals("white") ? Color.WHITE : Color.BLACK;
                gameId = id - 1;
                //drawChessBoard(server.listGames(authToken).get(gameId).game(), color);
                server.connectUser(authToken, gameId + 1);
            }
        }
        else
        {
            throw new ResponseException(500, "Error: not logged in");
        }
    }

    private void observeGame(String[] params) throws ResponseException
    {
        if(isLoggedIn())
        {
            checkParamAmount(1, params);
            int num;
            GameData data;
            try
            {
                num = Integer.parseInt(params[1]) - 1;
            } catch (Exception ex)
            {
                throw new ResponseException(500, "Error: invalid game ID " + params[1]);
            }
            try
            {
                data = server.listGames(authToken).get(num);
            } catch (Exception ex)
            {
                throw new ResponseException(500, "Error: game ID " + (num + 1) + " does not exist");
            }
            server.connectUser(authToken, num + 1);
            gameId = num;
            curState = State.IN_GAME;
        }
        else
        {
            throw new ResponseException(500, "Error: not logged in");
        }
    }

    public void redrawBoard(int id, Collection<ChessMove> legalMoves) throws ResponseException
    {
        drawChessBoard(server.listGames(authToken).get(id).game(), playerColor == Color.WHITE ? "white" : "black", legalMoves);
    }

    private void printHelp(String[] params) throws ResponseException
    {
        checkParamAmount(0, params);
        if(curState == State.SIGNED_OUT)
        {
            System.out.println("- register <USERNAME> <PASSWORD> <EMAIL>: Create an account to play!");
            System.out.println("- login <USERNAME> <PASSWORD>: Log in to your account!");
        }
        else if(curState == State.LOGGED_IN)
        {
            System.out.println("- create <NAME>: Creates a game with the name <NAME>.");
            System.out.println("- list: Lists all the currently available games.");
            System.out.println("- join <ID> [WHITE/BLACK]: Join a game with id <ID> and color [WHITE/BLACK].");
            System.out.println("- observe <ID>: View a game with id <ID>");
            System.out.println("- logout: Logs you out.");
        }
        else
        {
            System.out.println("- redraw: Redraws the current board from your perspective.");
            System.out.println("- leave: Leaves the current game if you are playing. Does not forfeit it.");
            System.out.println("- resign: Forfeits and leaves the match if you are a a part of it.");
            System.out.println("- legal <COL> <ROW>: Shows all legal moves of the piece located at COL,ROW by highlighting squares it can move to.");
            System.out.println("- move <COL> <ROW> <COL> <ROW>: Moves a piece from the first COL,ROW to the second COL, ROW; if it is valid.");
        }
        System.out.println("- quit: Exits the program. Have a good day!");
        System.out.println("- help: Prints these messages. Changes depending on if you're logged in or not, or currently in a game.");
    }

    private void drawChessBoard(ChessGame boardData, String color, Collection<ChessMove> collection)
    {
        System.out.println("\n");
        ChessBoard board = boardData.getBoard();
        String[] colorSequences = {SET_TEXT_COLOR_BLUE, SET_TEXT_COLOR_RED};
        List<ChessPosition> legalPositions = new ArrayList<>(List.of());
        List<ChessMove> legalMoves = collection == null ? null : new ArrayList<>(collection);
        if(legalMoves != null)
        {
            for (ChessMove move : legalMoves)
            {
                legalPositions.add(new ChessPosition(move.getEndPosition().getRow(), move.getEndPosition().getColumn(), null));
            }
        }
        char[] letters = {'a', 'b', 'c', 'd', 'e', 'f', 'g', 'h'};
        byte[] numbers = {8, 7, 6, 5, 4, 3, 2, 1};
        if(Objects.equals(color, "white"))
        {
            board = rotateBoard(board);
            letters = new char[]{'h', 'g', 'f', 'e', 'd', 'c', 'b', 'a'};
            numbers = new byte[]{1, 2, 3, 4, 5, 6, 7, 8};
            legalPositions.replaceAll(chessPosition -> new ChessPosition(7 - chessPosition.getRow(), 7 - chessPosition.getColumn()));
        }

        for(int i = 0; i < 10; i++)
        {
            if(i == 0 || i == 9)
            {
                System.out.print("    ");
            }
            for(int j = 0; j < 10; j++)
            {
                int extraSpaces = 2;
                if(i == 0 || i == 9)
                {
                    if(j > 0 && j < 9)
                    {
                        System.out.print(letters[j - 1]);
                    }
                }
                else
                {
                    if(j > 0 && j < 9)
                    {
                        ChessPiece piece = board.getPositionAt(i, j).getCurrentPiece();
                        printBGColor(i, j, !legalPositions.isEmpty() && legalPositions.contains(new ChessPosition(i, j, null)));
                        extraSpaces -= printPiece(piece, colorSequences); // proper offsets
                    }
                    else
                    {
                        System.out.print(RESET_BG_COLOR);
                        System.out.print("  ");
                        System.out.print(numbers[i - 1]);
                    }
                }
                for(int k = 0; k < extraSpaces; k++)
                {
                    System.out.print(" ");
                }
            }
            System.out.println(); // newline
        }
    }

    private void printBGColor(int row, int col, boolean legal)
    {
        int added = row + col;
        if(legal)
        {
            if(added % 2 == 1)
            {
                System.out.print(SET_BG_COLOR_DARK_GREEN);
            }
            else
            {
                System.out.print(SET_BG_COLOR_GREEN);
            }
        }
        else if(added % 2 == 1)
        {
            System.out.print(SET_BG_COLOR_BLACK);
        }
        else
        {
            System.out.print(SET_BG_COLOR_WHITE);
        }
    }

    private int printPiece(ChessPiece piece, String[] colors)
    { // white is RED, black is BLUE
        if(piece != null)
        {
            System.out.print(SET_TEXT_BOLD);
            System.out.print(colors[piece.getTeamColor() == ChessGame.TeamColor.WHITE ? 0 : 1]);
            System.out.print(" ");
            String pieceString = piece.toString().toUpperCase();
            System.out.print(pieceString);
            System.out.print(RESET_TEXT_BOLD_FAINT);
            System.out.print(SET_TEXT_COLOR_GREEN);
            return 1;
        }
        else
        {
            System.out.print(" ");
        }
        return 0;
    }

    private ChessBoard rotateBoard(ChessBoard board)
    {
        ChessPosition[][] oldPositions = board.getBoardPositions();
        int len = oldPositions.length;
        ChessBoard newBoard = new ChessBoard();
        for(int i = 0; i < len; i++)
        {
            for(int j = 0; j < len; j++)
            {
                newBoard.getBoardPositions()[i][j] = oldPositions[len - i - 1][len - j - 1];
            }
        }
        return newBoard;
    }

    private void checkParamAmount(int required, String[] actual) throws ResponseException
    {
        if(required + 1 != actual.length) // add 1 because params[0] is always the statement
        {
            throw new ResponseException(500, "Error: invalid number of arguments");
        }
    }

private boolean isLoggedIn() { return curState == State.LOGGED_IN; }
}
