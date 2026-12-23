package cn.onlinechat.web;

import cn.onlinechat.dao.CustomerDao;
import cn.onlinechat.dao.MessageDao;
import cn.onlinechat.service.ChatRoom;
import com.healthmarketscience.jackcess.Database;
import com.healthmarketscience.jackcess.DatabaseBuilder;

import javax.servlet.ServletContext;
import javax.servlet.ServletContextEvent;
import javax.servlet.ServletContextListener;
import javax.servlet.annotation.WebListener;
import java.io.File;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;

@WebListener
public class AppContextListener implements ServletContextListener {
    public static final String CHAT_ROOM = "chatRoom";
    public static final String CUSTOMER_DAO = "customerDao";
    public static final String DATABASE_PATH = "databasePath";

    @Override
    public void contextInitialized(ServletContextEvent event) {
        ServletContext context = event.getServletContext();
        File dataDirectory = new File(System.getProperty("onlinechat.dataDir",
                new File(System.getProperty("user.home"), ".online-chat").getPath()));
        File databaseFile = new File(dataDirectory, "school.mdb");
        try {
            Files.createDirectories(dataDirectory.toPath());
            if (!databaseFile.exists()) {
                String seed = context.getRealPath("/WEB-INF/data/school.mdb");
                if (seed != null && new File(seed).isFile()) {
                    Files.copy(new File(seed).toPath(), databaseFile.toPath());
                } else {
                    try (Database ignored = DatabaseBuilder.create(Database.FileFormat.V2000, databaseFile)) { }
                }
            }
            Class.forName("net.ucanaccess.jdbc.UcanaccessDriver");
            String jdbcUrl = "jdbc:ucanaccess://" + databaseFile.getAbsolutePath();
            try (Connection connection = DriverManager.getConnection(jdbcUrl)) {
                createIfMissing(connection, "T_CUSTOMER", "CREATE TABLE T_CUSTOMER (ACCOUNT TEXT(40) NOT NULL, [PASSWORD] TEXT(40) NOT NULL, CNAME TEXT(40) NOT NULL, CONSTRAINT PK_T_CUSTOMER PRIMARY KEY (ACCOUNT))");
                createIfMissing(connection, "T_PROFILE", "CREATE TABLE T_PROFILE (ACCOUNT TEXT(40) NOT NULL, "
                        + "BIO MEMO, DEPARTMENT TEXT(60), PHONE TEXT(40), EMAIL TEXT(100), "
                        + "CONSTRAINT PK_T_PROFILE PRIMARY KEY (ACCOUNT))");
                createIfMissing(connection, "T_MESSAGE", "CREATE TABLE T_MESSAGE (MSG_ID LONG NOT NULL, "
                        + "SENDER_ACCOUNT TEXT(40) NOT NULL, SENDER_NAME TEXT(40) NOT NULL, "
                        + "MSG_BODY MEMO NOT NULL, SENT_AT DATETIME NOT NULL, CONSTRAINT PK_T_MESSAGE PRIMARY KEY (MSG_ID))");
                createIfMissing(connection, "T_MESSAGE_REPLY", "CREATE TABLE T_MESSAGE_REPLY (MSG_ID LONG NOT NULL, "
                        + "ORIGINAL_ID LONG NOT NULL, CONSTRAINT PK_T_MESSAGE_REPLY PRIMARY KEY (MSG_ID))");
                createIfMissing(connection, "T_ATTACHMENT", "CREATE TABLE T_ATTACHMENT (MSG_ID LONG NOT NULL, "
                        + "STORAGE_KEY TEXT(36) NOT NULL, FILE_NAME TEXT(255) NOT NULL, FILE_BYTES LONG NOT NULL, "
                        + "MEDIA_TYPE TEXT(50) NOT NULL, CONSTRAINT PK_T_ATTACHMENT PRIMARY KEY (MSG_ID))");
                createIfMissing(connection, "T_MESSAGE_LIKE", "CREATE TABLE T_MESSAGE_LIKE (MSG_ID LONG NOT NULL, "
                        + "ACCOUNT TEXT(40) NOT NULL, CNAME TEXT(40) NOT NULL, "
                        + "CONSTRAINT PK_T_MESSAGE_LIKE PRIMARY KEY (MSG_ID, ACCOUNT))");
                insertDemoUserIfMissing(connection, "0001", "123456", "李方");
                insertDemoUserIfMissing(connection, "0002", "123456", "王伟");
                insertDemoUserIfMissing(connection, "chenyang", "123456", "陈阳");
                insertDemoUserIfMissing(connection, "likuankuan", "123456", "李宽宽");
                insertDemoUserIfMissing(connection, "ruchengguang", "123456", "茹程广");
                insertDemoUserIfMissing(connection, "wanghuijie", "123456", "王挥杰");
            }
            context.setAttribute(DATABASE_PATH, databaseFile.getAbsolutePath());
            context.setAttribute(CUSTOMER_DAO, new CustomerDao(jdbcUrl));
            context.setAttribute(CHAT_ROOM, new ChatRoom(new MessageDao(jdbcUrl)));
        } catch (Exception exception) {
            throw new IllegalStateException("无法初始化 Access 数据库", exception);
        }
    }

    private void createIfMissing(Connection connection, String table, String sql) throws java.sql.SQLException {
        try (ResultSet tables = connection.getMetaData().getTables(null, null, table, null)) {
            while (tables.next()) if (table.equalsIgnoreCase(tables.getString("TABLE_NAME"))) return;
        }
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate(sql);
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
