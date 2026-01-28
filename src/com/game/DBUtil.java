package com.game;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.sql.*;
import java.util.stream.Collectors;

public class DBUtil {
    // ★★★ 修改点1：增加 createDatabaseIfNotExist=true，确保没库也能连上 ★★★
    private static final String URL = "jdbc:mysql://localhost:3306/zjh_game?useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true&createDatabaseIfNotExist=true";
    private static final String USER = "root";
    private static final String PASSWORD = "123456"; // 记得改成你的密码

    static {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            e.printStackTrace();
        }
    }

    public static Connection getConn() throws SQLException {
        return DriverManager.getConnection(URL, USER, PASSWORD);
    }

    public static void close(Connection conn, PreparedStatement ps, ResultSet rs) {
        try {
            if (rs != null) rs.close();
            if (ps != null) ps.close();
            if (conn != null) conn.close();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    // ★★★ 修改点2：新增初始化数据库的方法 ★★★
    public static void initScript() {
        System.out.println("[系统启动] 正在检查并初始化数据库...");
        Connection conn = null;
        Statement stmt = null;
        try {
            // 1. 读取 schema.sql 文件
            // 注意：schema.sql 必须在 src 目录下（编译后在 classpath 根目录）
            InputStream is = DBUtil.class.getClassLoader().getResourceAsStream("schema.sql");
            if (is == null) {
                System.err.println("[错误] 找不到 schema.sql 文件，请确认文件位置！");
                return;
            }

            // 2. 读取文件内容
            BufferedReader reader = new BufferedReader(new InputStreamReader(is, "UTF-8"));
            String sqlContent = reader.lines().collect(Collectors.joining("\n"));

            // 3. 分割 SQL 语句 (以分号 ; 分割)
            // 注意：这里是一个简易分割器，不支持 SQL 内部包含分号的复杂情况（如存储过程）
            String[] sqls = sqlContent.split(";");

            conn = getConn();
            stmt = conn.createStatement();

            for (String sql : sqls) {
                String cleanSql = sql.trim();
                if (!cleanSql.isEmpty()) {
                    try {
                        stmt.execute(cleanSql);
                    } catch (SQLException e) {
                        // 忽略 "表已存在" 之类的错误，或者打印出来
                        // System.out.println("[SQL执行跳过] " + e.getMessage());
                    }
                }
            }
            System.out.println("[系统启动] 数据库脚本执行完毕！");

        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            close(conn, null, null);
            try { if(stmt != null) stmt.close(); } catch(Exception e){}
        }
    }
}