package service;

import dataaccess.DataAccess;
import exceptions.ResponseException;
import model.AuthData;
import model.UserData;
import requests.*;
import results.*;

import java.util.HashMap;
import java.util.HashSet;

public class UserService
{
    private final DataAccess dataAccess;
    public UserService(DataAccess dataAccess)
    {
        this.dataAccess = dataAccess;
    }

    public LoginResult registerUser(RegisterRequest registerRequest) throws ResponseException
    {
        return dataAccess.registerUser(registerRequest);
    }
    public LoginResult loginUser(LoginRequest loginRequest) throws ResponseException
    {
        return dataAccess.loginUser(loginRequest);
    }
    public void logoutUser(LogoutRequest logoutRequest) throws ResponseException
    {
        dataAccess.logoutUser(logoutRequest);
    }

    public void deleteUserData() throws ResponseException
    {
        dataAccess.clearUsers();
        dataAccess.clearAuthData();
    }

    public HashMap<Integer, UserData> getUserData()
    {
        return dataAccess.getUsers();
    }
    public HashSet<String> getAuthTokens()
    {
        return dataAccess.getAuthTokens();
    }
    public HashSet<AuthData> getAuthData() { return dataAccess.getAuthData(); }
    public boolean validToken(String token) { return dataAccess.getAuthTokens().contains(token); }

    public String findUsernameByAuthToken(String token) throws ResponseException { return dataAccess.findUsernameByAuthToken(token); }
}
