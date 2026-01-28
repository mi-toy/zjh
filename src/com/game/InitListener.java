package com.game;

import javax.servlet.ServletContextEvent;
import javax.servlet.ServletContextListener;
import javax.servlet.annotation.WebListener;

// 这个注解告诉 Tomcat 这是一个监听器，启动时要加载它
@WebListener
public class InitListener implements ServletContextListener {

    @Override
    public void contextInitialized(ServletContextEvent sce) {
        // Web 应用启动时执行
        System.out.println(">>> 游戏服务器启动中...");

        // 执行数据库脚本
        DBUtil.initScript();

        System.out.println(">>> 游戏服务器启动完成！");
    }

    @Override
    public void contextDestroyed(ServletContextEvent sce) {
        // Web 应用关闭时执行
        System.out.println(">>> 游戏服务器已停止。");
    }
}