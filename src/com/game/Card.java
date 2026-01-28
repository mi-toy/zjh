package com.game;

public class Card {
    // 花色: ♠(Spade), ♥(Heart), ♣(Club), ♦(Diamond)
    private String suit;
    // 点数: 2-10, J(11), Q(12), K(13), A(14)
    private int rank;
    private String rankStr; // 用于显示，如 "A", "K"

    public Card(String suit, int rank) {
        this.suit = suit;
        this.rank = rank;
        this.rankStr = convertRank(rank);
    }

    private String convertRank(int rank) {
        if(rank <= 10) return String.valueOf(rank);
        if(rank == 11) return "J";
        if(rank == 12) return "Q";
        if(rank == 13) return "K";
        if(rank == 14) return "A";
        return "?";
    }

    // 重写 toString 方便前端直接显示，例如 "♠A"
    @Override
    public String toString() {
        return suit + rankStr;
    }

    public int getRank() { return rank; }
}