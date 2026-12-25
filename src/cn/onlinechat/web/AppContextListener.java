package cn.onlinechat.web;

import cn.onlinechat.dao.CustomerDao;
import cn.onlinechat.dao.DmDao;
import cn.onlinechat.dao.MessageDao;
import cn.onlinechat.dao.RoomDao;
import cn.onlinechat.service.AttachmentStore;
import cn.onlinechat.service.AvatarStore;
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
    public static final String ROOM_DAO = "roomDao";
    public static final String ATTACHMENT_STORE = "attachmentStore";
    public static final String AVATAR_STORE = "avatarStore";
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
                createIfMissing(connection, "T_ROOM", "CREATE TABLE T_ROOM (ROOM_NO TEXT(16) NOT NULL, "
                        + "ROOM_NAME TEXT(60) NOT NULL, OWNER_ACCOUNT TEXT(40) NOT NULL, "
                        + "CREATED_AT DATETIME NOT NULL, ROOM_STATUS TEXT(16) NOT NULL, "
                        + "CONSTRAINT PK_T_ROOM PRIMARY KEY (ROOM_NO))");
                createIfMissing(connection, "T_ROOM_INFO", "CREATE TABLE T_ROOM_INFO (ROOM_NO TEXT(16) NOT NULL, "
                        + "DESCRIPTION MEMO, ANNOUNCEMENT MEMO, "
                        + "CONSTRAINT PK_T_ROOM_INFO PRIMARY KEY (ROOM_NO))");
                createIfMissing(connection, "T_ROOM_MEMBER", "CREATE TABLE T_ROOM_MEMBER (ROOM_NO TEXT(16) NOT NULL, "
                        + "ACCOUNT TEXT(40) NOT NULL, JOINED_AT DATETIME NOT NULL, "
                        + "CONSTRAINT PK_T_ROOM_MEMBER PRIMARY KEY (ROOM_NO, ACCOUNT))");
                createIfMissing(connection, "T_ROOM_REQUEST", "CREATE TABLE T_ROOM_REQUEST (ROOM_NO TEXT(16) NOT NULL, "
                        + "ACCOUNT TEXT(40) NOT NULL, REQ_STATUS TEXT(16) NOT NULL, "
                        + "REQUESTED_AT DATETIME NOT NULL, HANDLED_AT DATETIME, "
                        + "CONSTRAINT PK_T_ROOM_REQUEST PRIMARY KEY (ROOM_NO, ACCOUNT))");
                createIfMissing(connection, "T_ROOM_MESSAGE", "CREATE TABLE T_ROOM_MESSAGE (MSG_ID LONG NOT NULL, "
                        + "ROOM_NO TEXT(16) NOT NULL, CONSTRAINT PK_T_ROOM_MESSAGE PRIMARY KEY (MSG_ID))");
                createIfMissing(connection, "T_DM", "CREATE TABLE T_DM (DM_NO TEXT(16) NOT NULL, "
                        + "USER_A TEXT(40) NOT NULL, USER_B TEXT(40) NOT NULL, "
                        + "CREATED_AT DATETIME NOT NULL, LAST_MSG_ID LONG NOT NULL, LAST_MSG_AT DATETIME NOT NULL, "
                        + "USER_A_READ_ID LONG NOT NULL, USER_B_READ_ID LONG NOT NULL, "
                        + "CONSTRAINT PK_T_DM PRIMARY KEY (DM_NO))");
                createIfMissing(connection, "T_ROOM_READ", "CREATE TABLE T_ROOM_READ (ROOM_NO TEXT(16) NOT NULL, "
                        + "ACCOUNT TEXT(40) NOT NULL, LAST_READ_ID LONG NOT NULL, "
                        + "CONSTRAINT PK_T_ROOM_READ PRIMARY KEY (ROOM_NO, ACCOUNT))");
                createIfMissing(connection, "T_MESSAGE_RECALL", "CREATE TABLE T_MESSAGE_RECALL (MSG_ID LONG NOT NULL, "
                        + "RECALLED_BY TEXT(40) NOT NULL, RECALLED_AT DATETIME NOT NULL, "
                        + "CONSTRAINT PK_T_MESSAGE_RECALL PRIMARY KEY (MSG_ID))");
                createIfMissing(connection, "T_MESSAGE_DELETE", "CREATE TABLE T_MESSAGE_DELETE (MSG_ID LONG NOT NULL, "
                        + "ACCOUNT TEXT(40) NOT NULL, DELETED_AT DATETIME NOT NULL, "
                        + "CONSTRAINT PK_T_MESSAGE_DELETE PRIMARY KEY (MSG_ID, ACCOUNT))");
                createIfMissing(connection, "T_LOGIN_TOKEN", "CREATE TABLE T_LOGIN_TOKEN (TOKEN TEXT(64) NOT NULL, "
                        + "ACCOUNT TEXT(40) NOT NULL, EXPIRES_AT DATETIME NOT NULL, "
                        + "CONSTRAINT PK_T_LOGIN_TOKEN PRIMARY KEY (TOKEN))");
                createIfMissing(connection, "T_AVATAR", "CREATE TABLE T_AVATAR (ACCOUNT TEXT(40) NOT NULL, "
                        + "AVATAR_KEY TEXT(36) NOT NULL, UPDATED_AT DATETIME NOT NULL, "
                        + "CONSTRAINT PK_T_AVATAR PRIMARY KEY (ACCOUNT))");
                insertDemoUserIfMissing(connection, "0001", "123456", "李方");
                insertDemoUserIfMissing(connection, "0002", "123456", "王伟");
                insertDemoUserIfMissing(connection, "chenyang", "123456", "陈阳");
                insertDemoUserIfMissing(connection, "likuankuan", "123456", "李宽宽");
                insertDemoUserIfMissing(connection, "ruchengguang", "123456", "茹程广");
                insertDemoUserIfMissing(connection, "wanghuijie", "123456", "王挥杰");
            }
            AttachmentStore store = new AttachmentStore(dataDirectory.toPath().resolve("uploads"));
            AvatarStore avatarStore = new AvatarStore(
                    dataDirectory.toPath().resolve("uploads").resolve("avatars"),
                    jdbcUrl,
                    context.getContextPath());
            AvatarStore.install(avatarStore);
            CustomerDao customerDao = new CustomerDao(jdbcUrl);
            customerDao.purgeExpiredTokens();
            RoomDao roomDao = new RoomDao(jdbcUrl);
            DmDao dmDao = new DmDao(jdbcUrl);
            context.setAttribute(DATABASE_PATH, databaseFile.getAbsolutePath());
            context.setAttribute(CUSTOMER_DAO, customerDao);
            context.setAttribute(ROOM_DAO, roomDao);
            context.setAttribute(ATTACHMENT_STORE, store);
            context.setAttribute(AVATAR_STORE, avatarStore);
            context.setAttribute(CHAT_ROOM, new ChatRoom(new MessageDao(jdbcUrl), roomDao, dmDao));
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
