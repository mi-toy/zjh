package com.game;

public class User {
    private int id;
    private String username;
    private int chips;
    private boolean isAdmin;

    public User(int id, String username, int chips, boolean isAdmin) {
        this.id = id;
        this.username = username;
        this.chips = chips;
        this.isAdmin = isAdmin;
    }

    public int getId() { return id; }
    public String getUsername() { return username; }
    public int getChips() { return chips; }
    public void setChips(int chips) { this.chips = chips; }
    public boolean isAdmin() { return isAdmin; }
}