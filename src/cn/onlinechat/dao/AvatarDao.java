package cn.onlinechat.dao;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/** 数据库只保存账号与头像文件标识的关联，图片内容及旧文件清理由头像服务管理。 */
public final class AvatarDao {
    private final String jdbcUrl;

    public AvatarDao(String jdbcUrl) {
        this.jdbcUrl = jdbcUrl;
    }

    public Map<String, String> loadKeys() throws SQLException {
        Map<String, String> result = new HashMap<>();
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("SELECT ACCOUNT, AVATAR_KEY FROM T_AVATAR")) {
            while (rows.next()) {
                String account = rows.getString("ACCOUNT");
                String key = rows.getString("AVATAR_KEY");
                result.put(account, key);
            }
        }
        return result;
    }

    public void delete(String account) throws SQLException {
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement delete = connection.prepareStatement("DELETE FROM T_AVATAR WHERE ACCOUNT = ?")) {
            delete.setString(1, account);
            delete.executeUpdate();
        }
    }

    public void upsertKey(String account, String key) throws SQLException {
        Timestamp now = Timestamp.from(Instant.now());
        try (Connection connection = DriverManager.getConnection(jdbcUrl)) {
            connection.setAutoCommit(false);
            try {
                boolean exists;
                try (PreparedStatement query = connection.prepareStatement(
                        "SELECT ACCOUNT FROM T_AVATAR WHERE ACCOUNT = ?")) {
                    query.setString(1, account);
                    try (ResultSet rows = query.executeQuery()) {
                        exists = rows.next();
                    }
                }
                if (exists) {
                    try (PreparedStatement update = connection.prepareStatement(
                            "UPDATE T_AVATAR SET AVATAR_KEY = ?, UPDATED_AT = ? WHERE ACCOUNT = ?")) {
                        update.setString(1, key);
                        update.setTimestamp(2, now);
                        update.setString(3, account);
                        if (update.executeUpdate() != 1) throw new SQLException("头像记录未能更新");
                    }
                } else {
                    try (PreparedStatement insert = connection.prepareStatement(
                            "INSERT INTO T_AVATAR (ACCOUNT, AVATAR_KEY, UPDATED_AT) VALUES (?, ?, ?)")) {
                        insert.setString(1, account);
                        insert.setString(2, key);
                        insert.setTimestamp(3, now);
                        if (insert.executeUpdate() != 1) throw new SQLException("头像记录未能保存");
                    }
                }
                connection.commit();
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }
}
