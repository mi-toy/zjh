CREATE DATABASE IF NOT EXISTS zjh_game DEFAULT CHARSET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE zjh_game;

CREATE TABLE IF NOT EXISTS users (
    id INT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(50) UNIQUE NOT NULL,
    password VARCHAR(50) NOT NULL,
    chips INT DEFAULT 1000,
    is_admin TINYINT(1) DEFAULT 0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- 插入一个测试管理员账号 (账号: admin, 密码: 123)
INSERT IGNORE INTO users (username, password, chips, is_admin) VALUES ('mito', '123456', 999999, 1);