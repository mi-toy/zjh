package com.game;

import java.util.*;

public class GameUtils {
    private static final String[] SUITS = {"♠", "♥", "♣", "♦"};

    // 牌型权重
    public static final int TYPE_BAOZI = 6000000;
    public static final int TYPE_SHUNJIN = 5000000;
    public static final int TYPE_JINHUA = 4000000;
    public static final int TYPE_SHUNZI = 3000000;
    public static final int TYPE_DUIZI = 2000000;
    public static final int TYPE_DANPAI = 1000000;

    public static List<Card> getNewDeck() {
        List<Card> deck = new ArrayList<>();
        for (String suit : SUITS) {
            for (int i = 2; i <= 14; i++) deck.add(new Card(suit, i));
        }
        Collections.shuffle(deck);
        return deck;
    }

    public static boolean compare(List<Card> hand1, List<Card> hand2) {
        int score1 = getHandScore(hand1);
        int score2 = getHandScore(hand2);

        // --- 235 吃 豹子 逻辑 ---
        boolean isBaozi1 = score1 >= TYPE_BAOZI;
        boolean isBaozi2 = score2 >= TYPE_BAOZI;
        boolean is235_1 = isSpecial235(hand1);
        boolean is235_2 = isSpecial235(hand2);

        if (is235_1 && isBaozi2) return true;
        if (isBaozi1 && is235_2) return false;
        // ---------------------------

        return score1 > score2;
    }

    private static boolean isSpecial235(List<Card> hand) {
        boolean isFlush = hand.stream().map(c -> c.toString().substring(0,1)).distinct().count() == 1;
        if (isFlush) return false; // 同花235是金花，不算特殊牌

        Set<Integer> ranks = new HashSet<>();
        for (Card c : hand) ranks.add(c.getRank());
        return ranks.contains(2) && ranks.contains(3) && ranks.contains(5);
    }

    private static int getHandScore(List<Card> hand) {
        hand.sort(Comparator.comparingInt(Card::getRank));

        int r1 = hand.get(0).getRank();
        int r2 = hand.get(1).getRank();
        int r3 = hand.get(2).getRank();

        boolean isFlush = hand.stream().map(c -> c.toString().substring(0,1)).distinct().count() == 1;

        // ★★★ 修复：移除 A-2-3 (14,2,3) 作为顺子的逻辑 ★★★
        boolean isStraight = (r1 + 1 == r2 && r2 + 1 == r3);

        int typeScore = 0;
        int cardScore = r3 * 10000 + r2 * 100 + r1;

        if (r1 == r2 && r2 == r3) {
            typeScore = TYPE_BAOZI;
        }
        else if (isFlush && isStraight) {
            typeScore = TYPE_SHUNJIN;
        }
        else if (isFlush) {
            typeScore = TYPE_JINHUA;
        }
        else if (isStraight) {
            typeScore = TYPE_SHUNZI;
        }
        else if (r1 == r2 || r2 == r3 || r1 == r3) {
            typeScore = TYPE_DUIZI;
            if (r1 == r2) cardScore = r1 * 10000 + r3;
            else if (r2 == r3) cardScore = r2 * 10000 + r1;
            else cardScore = r1 * 10000 + r2;
        }
        else {
            typeScore = TYPE_DANPAI;
        }

        return typeScore + cardScore;
    }
}