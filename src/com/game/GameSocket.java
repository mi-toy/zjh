package com.game;

import javax.websocket.*;
import javax.websocket.server.ServerEndpoint;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

@ServerEndpoint("/zjh")
public class GameSocket {
    private static final List<Player> seatedPlayers = new CopyOnWriteArrayList<>();
    private static boolean isPlaying = false;
    private static int currentTurnIndex = 0;
    private static int dealerIndex = -1;
    private static int pot = 0;
    private static int currentBaseBet = 1;
    private static int minUnit = 1;

    private static final UserDao userDao = new UserDao();

    static class Player {
        Session session;
        int userId;
        String name;
        boolean isAdmin;
        int index;
        int balance;
        List<Card> hand;
        boolean hasFolded = false;
        boolean isReady = false;
        boolean hasSeenCard = false;
        boolean hasLost = false;

        public Player(Session s, User user, int i) {
            this.session = s;
            this.userId = user.getId();
            this.name = user.getUsername();
            this.balance = user.getChips();
            this.isAdmin = user.isAdmin();
            this.index = i;
        }
    }

    @OnOpen
    public void onOpen(Session session) {}

    @OnClose
    public void onClose(Session session) {
        Player p = getPlayer(session);
        if(p != null) {
            seatedPlayers.remove(p);
            for(int i=0; i<seatedPlayers.size(); i++) seatedPlayers.get(i).index = i;
            if(seatedPlayers.isEmpty()) resetGameGlobal();
            broadcastRoomInfo();
        }
    }

    private void resetGameGlobal() {
        isPlaying = false;
        pot = 0;
        currentBaseBet = 1;
        dealerIndex = -1;
    }

    @OnMessage
    public void onMessage(String message, Session session) {
        String[] parts = message.split(":", 3);
        String type = parts[0];

        if ("auth_login".equals(type)) {
            String u = parts[1];
            String p = parts[2];
            User user = userDao.login(u, p);
            if (user == null) {
                sendJson(session, "{\"type\":\"err\", \"msg\":\"账号或密码错误！\"}");
                return;
            }
            for(Player existing : seatedPlayers) {
                if(existing.userId == user.getId()) {
                    sendJson(session, "{\"type\":\"err\", \"msg\":\"该账号已在游戏中！\"}");
                    return;
                }
            }
            joinTable(session, user);
        }
        else if ("auth_register".equals(type)) {
            String u = parts[1];
            String p = parts[2];
            if (userDao.register(u, p)) {
                User user = userDao.login(u, p);
                joinTable(session, user);
            } else {
                sendJson(session, "{\"type\":\"err\", \"msg\":\"注册失败，用户名已存在\"}");
            }
        }
        else if ("admin_get_list".equals(type)) {
            Player p = getPlayer(session);
            if (p != null && p.isAdmin) {
                List<User> allUsers = userDao.getAllUsers();
                StringBuilder json = new StringBuilder("[");
                for(User u : allUsers) {
                    json.append(String.format("{\"id\":%d,\"username\":\"%s\",\"chips\":%d,\"isAdmin\":%b},",
                            u.getId(), u.getUsername(), u.getChips(), u.isAdmin()));
                }
                if(json.length() > 1) json.deleteCharAt(json.length()-1);
                json.append("]");
                sendJson(session, "{\"type\":\"admin_user_list\", \"data\":" + json.toString() + "}");
            }
        }
        else if ("admin_set_chips".equals(type)) {
            Player p = getPlayer(session);
            if (p != null && p.isAdmin) {
                try {
                    int targetId = Integer.parseInt(parts[1]);
                    int newAmount = Integer.parseInt(parts[2]);
                    userDao.updateChips(targetId, newAmount);
                    boolean isOnline = false;
                    for(Player targetP : seatedPlayers) {
                        if(targetP.userId == targetId) {
                            targetP.balance = newAmount;
                            isOnline = true;
                            sendJson(targetP.session, "{\"type\":\"msg\", \"content\":\"管理员修改了你的筹码为 " + newAmount + "\"}");
                        }
                    }
                    sendJson(session, "{\"type\":\"msg\", \"content\":\"修改成功\"}");
                    onMessage("admin_get_list", session);
                    if(isOnline) broadcastRoomInfo();
                } catch (Exception e) { e.printStackTrace(); }
            }
        }
        else if ("action".equals(type)) {
            // action:chat:内容 可能包含冒号，所以 split limit 设为 3
            String[] actionParts = message.split(":", 3);
            String content = actionParts[1];
            if(actionParts.length > 2) content += ":" + actionParts[2];
            handleAction(session, content);
        }
    }

    private void joinTable(Session session, User user) {
        if (seatedPlayers.size() >= 5) {
            sendJson(session, "{\"type\":\"err\", \"msg\":\"房间已满\"}");
            return;
        }
        Player newP = new Player(session, user, seatedPlayers.size());
        if (isPlaying) {
            newP.hasFolded = true;
            newP.hasLost = true;
            newP.hand = new ArrayList<>();
        }
        seatedPlayers.add(newP);
        sendJson(session, String.format("{\"type\":\"welcome\", \"seatIndex\":%d, \"players\":%s}", newP.index, getPlayerJson()));
        broadcastRoomInfo();
    }

    private synchronized void handleAction(Session s, String content) {
        Player p = getPlayer(s);
        if (p == null) return;

        String[] args = content.split(":", 2); // 分割命令和参数
        String command = args[0];

        // ★★★ 新增：聊天功能 ★★★
        if ("chat".equals(command)) {
            String chatMsg = (args.length > 1) ? args[1] : "";
            // 防止XSS或过长消息（简单截断）
            if(chatMsg.length() > 30) chatMsg = chatMsg.substring(0, 30);
            broadcast(String.format("{\"type\":\"chat\", \"seatIndex\":%d, \"msg\":\"%s\"}", p.index, chatMsg));
            return;
        }

        if ("ready".equals(command)) {
            if(isPlaying) return;
            p.isReady = !p.isReady;
            broadcastRoomInfo();
            checkStartGame();
            return;
        }

        // 互动功能
        if ("interact".equals(command)) {
            String[] iArgs = content.split(":"); // 重新分割以获取更多参数
            int targetIdx = Integer.parseInt(iArgs[1]);
            String kind = iArgs[2];
            p.balance -= 1;
            userDao.updateChips(p.userId, p.balance);
            broadcast(String.format("{\"type\":\"interaction\", \"fromSeat\":%d, \"toSeat\":%d, \"kind\":\"%s\"}", p.index, targetIdx, kind));
            broadcastRoomInfo();
            return;
        }

        if ("look".equals(command)) {
            if (!isPlaying || p.hasFolded || p.hasLost) return;
            p.hasSeenCard = true;
            sendJson(p.session, String.format("{\"type\":\"see_cards\", \"hand\":%s}", listToJson(p.hand)));
            broadcast(String.format("{\"type\":\"player_seen\", \"seatIndex\":%d}", p.index));
            broadcastRoomInfo();
            return;
        }

        if (!isPlaying || p.index != currentTurnIndex) return;

        if ("call".equals(command)) {
            int inputBet = 0;
            // 重新解析参数
            String[] cArgs = content.split(":");
            try { inputBet = (cArgs.length > 1) ? Integer.parseInt(cArgs[1]) : currentBaseBet; } catch (NumberFormatException e) { inputBet = currentBaseBet; }
            if (inputBet < currentBaseBet) inputBet = currentBaseBet;
            if (inputBet > currentBaseBet) {
                currentBaseBet = inputBet;
                broadcast(String.format("{\"type\":\"msg\", \"content\":\"%s 加注到了 %d\"}", p.name, currentBaseBet));
            }
            int cost = p.hasSeenCard ? inputBet * 2 : inputBet;

            p.balance -= cost;
            pot += cost;
            userDao.updateChips(p.userId, p.balance);
            broadcastPotUpdate(cost, p.index);
            broadcastRoomInfo();
            nextTurn();
        }
        else if ("fold".equals(command)) {
            if (!p.hasSeenCard) { sendJson(s, "{\"type\":\"err\", \"msg\":\"规则限制：必须先【看牌】才能弃牌！\"}"); return; }
            p.hasFolded = true;
            broadcast(String.format("{\"type\":\"player_fold\", \"seatIndex\":%d}", p.index));
            nextTurn();
        }
        else if ("compare".equals(command)) {
            String[] cArgs = content.split(":");
            int targetIdx = Integer.parseInt(cArgs[1]);
            Player target = null;
            for(Player player : seatedPlayers) { if(player.index == targetIdx) { target = player; break; } }
            if (target == null || target.hasFolded || target.hasLost) { sendJson(s, "{\"type\":\"err\", \"msg\":\"无效的比牌对象\"}"); return; }

            int baseCost = p.hasSeenCard ? currentBaseBet * 2 : currentBaseBet;
            int cost = baseCost * 2;

            p.balance -= cost;
            pot += cost;
            userDao.updateChips(p.userId, p.balance);
            broadcastPotUpdate(cost, p.index);
            broadcastRoomInfo();

            boolean challengerWins = GameUtils.compare(p.hand, target.hand);
            Player winner = challengerWins ? p : target;
            Player loser = challengerWins ? target : p;
            loser.hasLost = true;

            if (!loser.hasSeenCard) {
                loser.hasSeenCard = true;
                sendJson(loser.session, String.format("{\"type\":\"see_cards\", \"hand\":%s}", listToJson(loser.hand)));
            }
            broadcast(String.format("{\"type\":\"compare_result\", \"winner\":%d, \"loser\":%d, \"winnerName\":\"%s\", \"loserName\":\"%s\"}",
                    winner.index, loser.index, winner.name, loser.name));
            nextTurn();
        }
    }

    private void checkStartGame() {
        if (seatedPlayers.size() < 2) return;
        for (Player p : seatedPlayers) { if (!p.isReady) return; }
        startGame();
    }

    private void startGame() {
        isPlaying = true;
        pot = 0;
        currentBaseBet = minUnit;
        if (dealerIndex == -1) dealerIndex = new Random().nextInt(seatedPlayers.size());
        else if (dealerIndex >= seatedPlayers.size()) dealerIndex = 0;

        int ante = 1;
        for (Player p : seatedPlayers) {
            p.balance -= ante;
            userDao.updateChips(p.userId, p.balance);
            pot += ante;
            p.hand = new ArrayList<>();
            p.hasFolded = false;
            p.hasLost = false;
            p.hasSeenCard = false;
            p.isReady = false;
        }
        List<Card> deck = GameUtils.getNewDeck();
        for (Player p : seatedPlayers) {
            p.hand.add(deck.remove(0));
            p.hand.add(deck.remove(0));
            p.hand.add(deck.remove(0));
        }
        currentTurnIndex = dealerIndex;
        broadcast(String.format("{\"type\":\"game_start\", \"dealer\":%d, \"pot\":%d, \"turn\":%d, \"baseBet\":%d}", dealerIndex, pot, currentTurnIndex, currentBaseBet));
        broadcastRoomInfo();
    }

    private void nextTurn() {
        long activeCount = seatedPlayers.stream().filter(p -> !p.hasFolded && !p.hasLost).count();
        if (activeCount <= 1) { gameOver(); return; }
        int loop = 0;
        do {
            currentTurnIndex = (currentTurnIndex + 1) % seatedPlayers.size();
            loop++;
        } while ((seatedPlayers.get(currentTurnIndex).hasFolded || seatedPlayers.get(currentTurnIndex).hasLost) && loop < 10);
        broadcast(String.format("{\"type\":\"turn\", \"seatIndex\":%d, \"baseBet\":%d}", currentTurnIndex, currentBaseBet));
    }

    private void gameOver() {
        isPlaying = false;
        Player winner = seatedPlayers.stream().filter(p -> !p.hasFolded && !p.hasLost).findFirst().orElse(null);
        if(winner != null) {
            winner.balance += pot;
            userDao.updateChips(winner.userId, winner.balance);
            dealerIndex = winner.index;
            broadcast(String.format("{\"type\":\"game_over\", \"winnerName\":\"%s\", \"winAmount\":%d, \"winnerIndex\":%d}", winner.name, pot, winner.index));
        }
        StringBuilder allHandsJson = new StringBuilder("[");
        for(Player p : seatedPlayers) {
            allHandsJson.append(String.format("{\"seatIndex\":%d, \"hand\":%s},", p.index, listToJson(p.hand)));
        }
        if(allHandsJson.length() > 1) allHandsJson.deleteCharAt(allHandsJson.length() - 1);
        allHandsJson.append("]");
        broadcast(String.format("{\"type\":\"show_all_hands\", \"data\":%s}", allHandsJson.toString()));
        broadcastRoomInfo();
    }

    private Player getPlayer(Session s) { return seatedPlayers.stream().filter(p -> p.session.equals(s)).findFirst().orElse(null); }
    private void broadcast(String msg) { for(Player p : seatedPlayers) sendJson(p.session, msg); }
    private void sendJson(Session s, String msg) { try { s.getBasicRemote().sendText(msg); } catch (IOException e) {} }
    private void broadcastRoomInfo() { broadcast(String.format("{\"type\":\"update_players\", \"players\":%s}", getPlayerJson())); }
    private void broadcastPotUpdate(int amount, int seatIdx) { broadcast(String.format("{\"type\":\"pot_update\", \"amount\":%d, \"fromSeat\":%d, \"total\":%d}", amount, seatIdx, pot)); }

    private String getPlayerJson() {
        StringBuilder sb = new StringBuilder("[");
        for (Player p : seatedPlayers) {
            sb.append(String.format("{\"name\":\"%s\",\"index\":%d,\"balance\":%d,\"isAdmin\":%b,\"isReady\":%b,\"hasSeen\":%b,\"folded\":%b,\"lost\":%b},",
                    p.name, p.index, p.balance, p.isAdmin, p.isReady, p.hasSeenCard, p.hasFolded, p.hasLost));
        }
        if (sb.length() > 1) sb.deleteCharAt(sb.length() - 1);
        sb.append("]");
        return sb.toString();
    }

    private String listToJson(List<Card> cards) {
        if (cards == null) return "[]";
        StringBuilder sb = new StringBuilder("[");
        for(Card c : cards) sb.append("\"").append(c.toString()).append("\",");
        if(sb.length()>1) sb.deleteCharAt(sb.length()-1);
        sb.append("]");
        return sb.toString();
    }
}