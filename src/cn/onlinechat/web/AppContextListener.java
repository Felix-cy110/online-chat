package cn.onlinechat.web;

import cn.onlinechat.dao.CustomerDao;
import cn.onlinechat.service.ChatRoom;
import com.healthmarketscience.jackcess.Database;
import com.healthmarketscience.jackcess.DatabaseBuilder;

import javax.servlet.ServletContext;
import javax.servlet.ServletContextEvent;
import javax.servlet.ServletContextListener;
import javax.servlet.annotation.WebListener;
import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;

@WebListener
public class AppContextListener implements ServletContextListener {
    public static final String CHAT_ROOM = "chatRoom";
    public static final String CUSTOMER_DAO = "customerDao";

    @Override
    public void contextInitialized(ServletContextEvent event) {
        ServletContext context = event.getServletContext();
        String dataPath = context.getRealPath("/WEB-INF/data");
        if (dataPath == null) throw new IllegalStateException("Tomcat 必须以展开目录方式部署此应用");
        File dataDirectory = new File(dataPath);
        File databaseFile = new File(dataDirectory, "school.mdb");
        try {
            if (!dataDirectory.exists() && !dataDirectory.mkdirs()) {
                throw new IllegalStateException("无法创建 Access 数据目录");
            }
            if (!databaseFile.exists()) {
                try (Database ignored = DatabaseBuilder.create(Database.FileFormat.V2000, databaseFile)) { }
            }
            Class.forName("net.ucanaccess.jdbc.UcanaccessDriver");
            String jdbcUrl = "jdbc:ucanaccess://" + databaseFile.getAbsolutePath();
            try (Connection connection = DriverManager.getConnection(jdbcUrl);
                 Statement statement = connection.createStatement()) {
                statement.execute("CREATE TABLE T_CUSTOMER (ACCOUNT TEXT(40) NOT NULL, [PASSWORD] TEXT(40) NOT NULL, CNAME TEXT(40) NOT NULL, CONSTRAINT PK_T_CUSTOMER PRIMARY KEY (ACCOUNT))");
            } catch (java.sql.SQLException tableExists) {
                String message = tableExists.getMessage().toLowerCase();
                if (!message.contains("already exists") && !message.contains("object name already exists")) throw tableExists;
            }
            try (Connection connection = DriverManager.getConnection(jdbcUrl)) {
                insertDemoUserIfMissing(connection, "0001", "123456", "李方");
                insertDemoUserIfMissing(connection, "0002", "123456", "王伟");
                insertDemoUserIfMissing(connection, "chenyang", "123456", "chenyang");
                insertDemoUserIfMissing(connection, "likuankuan", "123456", "likuankuan");
                insertDemoUserIfMissing(connection, "ruchengguang", "123456", "ruchengguang");
                insertDemoUserIfMissing(connection, "wanghuijie", "123456", "wanghuijie");
            }
            context.setAttribute(CUSTOMER_DAO, new CustomerDao(jdbcUrl));
            context.setAttribute(CHAT_ROOM, new ChatRoom());
        } catch (Exception exception) {
            throw new IllegalStateException("无法初始化 Access 数据库", exception);
        }
    }

    private void insertDemoUserIfMissing(Connection connection, String account, String password, String name) throws Exception {
        try (PreparedStatement query = connection.prepareStatement("SELECT ACCOUNT FROM T_CUSTOMER WHERE ACCOUNT = ?")) {
            query.setString(1, account);
            try (ResultSet result = query.executeQuery()) {
                if (result.next()) return;
            }
        }
        try (PreparedStatement insert = connection.prepareStatement("INSERT INTO T_CUSTOMER (ACCOUNT, [PASSWORD], CNAME) VALUES (?, ?, ?)")) {
            insert.setString(1, account);
            insert.setString(2, password);
            insert.setString(3, name);
            insert.executeUpdate();
        }
    }

    @Override
    public void contextDestroyed(ServletContextEvent event) { }
}
