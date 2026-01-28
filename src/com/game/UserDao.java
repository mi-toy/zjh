package com.game;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class UserDao {

    public User login(String username, String password) {
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConn();
            String sql = "SELECT * FROM users WHERE username = ? AND password = ?";
            ps = conn.prepareStatement(sql);
            ps.setString(1, username);
            ps.setString(2, password);
            rs = ps.executeQuery();
            if (rs.next()) {
                return new User(
                        rs.getInt("id"),
                        rs.getString("username"),
                        rs.getInt("chips"),
                        rs.getBoolean("is_admin")
                );
            }
        } catch (Exception e) { e.printStackTrace(); } finally { DBUtil.close(conn, ps, rs); }
        return null;
    }

    public boolean register(String username, String password) {
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConn();
            // 注册送100筹码
            String sql = "INSERT INTO users (username, password, chips, is_admin) VALUES (?, ?, 200, 0)";
            ps = conn.prepareStatement(sql);
            ps.setString(1, username);
            ps.setString(2, password);
            int rows = ps.executeUpdate();
            return rows > 0;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        } finally { DBUtil.close(conn, ps, null); }
    }

    public void updateChips(int userId, int newChips) {
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConn();
            String sql = "UPDATE users SET chips = ? WHERE id = ?";
            ps = conn.prepareStatement(sql);
            ps.setInt(1, newChips);
            ps.setInt(2, userId);
            ps.executeUpdate();
        } catch (Exception e) { e.printStackTrace(); } finally { DBUtil.close(conn, ps, null); }
    }

    // ★★★ 新增：获取所有用户列表 (供管理员使用) ★★★
    public List<User> getAllUsers() {
        List<User> list = new ArrayList<>();
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConn();
            // 按ID倒序排列，新注册的在前面
            String sql = "SELECT * FROM users ORDER BY id DESC";
            ps = conn.prepareStatement(sql);
            rs = ps.executeQuery();
            while (rs.next()) {
                list.add(new User(
                        rs.getInt("id"),
                        rs.getString("username"),
                        rs.getInt("chips"),
                        rs.getBoolean("is_admin")
                ));
            }
        } catch (Exception e) { e.printStackTrace(); } finally { DBUtil.close(conn, ps, rs); }
        return list;
    }
}