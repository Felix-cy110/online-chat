package cn.onlinechat.web;

import cn.onlinechat.dao.CustomerDao;
import cn.onlinechat.service.ChatRoom;
import org.h2.jdbcx.JdbcDataSource;

import javax.servlet.ServletContext;
import javax.servlet.ServletContextEvent;
import javax.servlet.ServletContextListener;
import javax.servlet.annotation.WebListener;
import java.sql.Connection;
import java.sql.Statement;
import java.nio.file.Files;
import java.nio.file.Paths;

@WebListener
public class AppContextListener implements ServletContextListener {
    public static final String CHAT_ROOM = "chatRoom";
    public static final String CUSTOMER_DAO = "customerDao";

    @Override
    public void contextInitialized(ServletContextEvent event) {
        ServletContext context = event.getServletContext();
        String dbPath = context.getRealPath("/WEB-INF/data/online-chat");
        if (dbPath == null) throw new IllegalStateException("Tomcat 必须以展开目录方式部署此应用");
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:file:" + dbPath + ";AUTO_SERVER=TRUE");
        dataSource.setUser("sa");
        dataSource.setPassword("");
        try {
            Files.createDirectories(Paths.get(dbPath).getParent());
            try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE IF NOT EXISTS T_CUSTOMER (ACCOUNT VARCHAR(40) PRIMARY KEY, PASSWORD VARCHAR(100) NOT NULL, CNAME VARCHAR(40) NOT NULL)");
            statement.execute("MERGE INTO T_CUSTOMER (ACCOUNT, PASSWORD, CNAME) KEY(ACCOUNT) VALUES ('0001', '123456', '李方')");
            statement.execute("MERGE INTO T_CUSTOMER (ACCOUNT, PASSWORD, CNAME) KEY(ACCOUNT) VALUES ('0002', '123456', '王伟')");
            context.setAttribute(CUSTOMER_DAO, new CustomerDao(dataSource));
            context.setAttribute(CHAT_ROOM, new ChatRoom());
            }
        } catch (Exception exception) {
            throw new IllegalStateException("无法初始化聊天系统数据库", exception);
        }
    }

    @Override
    public void contextDestroyed(ServletContextEvent event) { }
}
