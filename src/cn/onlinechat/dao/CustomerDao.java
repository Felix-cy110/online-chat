package cn.onlinechat.dao;

import cn.onlinechat.model.Customer;
import cn.onlinechat.model.Profile;

import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class CustomerDao {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final String jdbcUrl;

    public CustomerDao(String jdbcUrl) {
        this.jdbcUrl = jdbcUrl;
    }

    public Customer authenticate(String account, String password) throws SQLException {
        String sql = "SELECT ACCOUNT, CNAME FROM T_CUSTOMER WHERE ACCOUNT = ? AND [PASSWORD] = ?";
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, account);
            statement.setString(2, password);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? new Customer(result.getString("ACCOUNT"), result.getString("CNAME")) : null;
            }
        }
    }

    public synchronized boolean register(String account, String password, String name) throws SQLException {
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement query = connection.prepareStatement("SELECT ACCOUNT FROM T_CUSTOMER WHERE ACCOUNT = ?")) {
            query.setString(1, account);
            try (ResultSet result = query.executeQuery()) {
                if (result.next()) return false;
            }
        }
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement insert = connection.prepareStatement(
                     "INSERT INTO T_CUSTOMER (ACCOUNT, [PASSWORD], CNAME) VALUES (?, ?, ?)")) {
            insert.setString(1, account);
            insert.setString(2, password);
            insert.setString(3, name);
            insert.executeUpdate();
            return true;
        }
    }

    // 老账号可能从未填写扩展资料，左连接使这些账号仍能读到姓名并首次编辑资料。
    public Profile profile(String account) throws SQLException {
        String sql = "SELECT c.ACCOUNT, c.CNAME, p.BIO, p.DEPARTMENT, p.PHONE, p.EMAIL FROM T_CUSTOMER c "
                + "LEFT JOIN T_PROFILE p ON c.ACCOUNT = p.ACCOUNT WHERE c.ACCOUNT = ?";
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement query = connection.prepareStatement(sql)) {
            query.setString(1, account);
            try (ResultSet rows = query.executeQuery()) {
                return rows.next() ? new Profile(rows.getString("ACCOUNT"), rows.getString("CNAME"),
                        rows.getString("BIO"), rows.getString("DEPARTMENT"), rows.getString("PHONE"), rows.getString("EMAIL")) : null;
            }
        }
    }

    /** 姓名、扩展资料、密码和旧凭证一起提交。当前密码校验失败时回滚并返回 false。 */
    public synchronized boolean saveProfile(Profile profile, String currentPassword, String newPassword) throws SQLException {
        String account = profile.getAccount();
        try (Connection connection = DriverManager.getConnection(jdbcUrl)) {
            connection.setAutoCommit(false);
            try {
                boolean changePassword = !newPassword.isEmpty();
                if (changePassword) {
                    try (PreparedStatement query = connection.prepareStatement(
                            "SELECT [PASSWORD] FROM T_CUSTOMER WHERE ACCOUNT = ?")) {
                        query.setString(1, account);
                        try (ResultSet rows = query.executeQuery()) {
                            if (!rows.next() || !currentPassword.equals(rows.getString(1))) {
                                connection.rollback();
                                return false;
                            }
                        }
                    }
                }
                String customerSql = changePassword
                        ? "UPDATE T_CUSTOMER SET CNAME = ?, [PASSWORD] = ? WHERE ACCOUNT = ?"
                        : "UPDATE T_CUSTOMER SET CNAME = ? WHERE ACCOUNT = ?";
                try (PreparedStatement update = connection.prepareStatement(customerSql)) {
                    update.setString(1, profile.getName());
                    if (changePassword) update.setString(2, newPassword);
                    update.setString(changePassword ? 3 : 2, account);
                    if (update.executeUpdate() != 1) throw new SQLException("账号未能更新");
                }
                boolean exists;
                try (PreparedStatement query = connection.prepareStatement(
                        "SELECT ACCOUNT FROM T_PROFILE WHERE ACCOUNT = ?")) {
                    query.setString(1, account);
                    try (ResultSet rows = query.executeQuery()) { exists = rows.next(); }
                }
                String sql = exists
                        ? "UPDATE T_PROFILE SET BIO = ?, DEPARTMENT = ?, PHONE = ?, EMAIL = ? WHERE ACCOUNT = ?"
                        : "INSERT INTO T_PROFILE (BIO, DEPARTMENT, PHONE, EMAIL, ACCOUNT) VALUES (?, ?, ?, ?, ?)";
                try (PreparedStatement update = connection.prepareStatement(sql)) {
                    update.setString(1, profile.getBio());
                    update.setString(2, profile.getDepartment());
                    update.setString(3, profile.getPhone());
                    update.setString(4, profile.getEmail());
                    update.setString(5, account);
                    if (update.executeUpdate() != 1) throw new SQLException("个人资料未能保存");
                }
                if (changePassword) {
                    try (PreparedStatement revoke = connection.prepareStatement(
                            "DELETE FROM T_LOGIN_TOKEN WHERE ACCOUNT = ?")) {
                        revoke.setString(1, account);
                        revoke.executeUpdate();
                    }
                }
                connection.commit();
                return true;
            } catch (SQLException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }

    private String generateToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        StringBuilder sb = new StringBuilder(64);
        for (byte b : bytes) {
            sb.append(String.format(Locale.ROOT, "%02x", b & 0xff));
        }
        return sb.toString();
    }

    // 先清理再写入，两步共用事务，避免签发新凭证失败时连原有凭证也丢失。
    public synchronized String issueLoginToken(String account, Instant expiresAt) throws SQLException {
        try (Connection connection = DriverManager.getConnection(jdbcUrl)) {
            connection.setAutoCommit(false);
            try {
                try (PreparedStatement clear = connection.prepareStatement(
                        "DELETE FROM T_LOGIN_TOKEN WHERE ACCOUNT = ?")) {
                    clear.setString(1, account);
                    clear.executeUpdate();
                }
                String token = generateToken();
                try (PreparedStatement insert = connection.prepareStatement(
                        "INSERT INTO T_LOGIN_TOKEN (TOKEN, ACCOUNT, EXPIRES_AT) VALUES (?, ?, ?)")) {
                    insert.setString(1, token);
                    insert.setString(2, account);
                    insert.setTimestamp(3, Timestamp.from(expiresAt));
                    if (insert.executeUpdate() != 1) throw new SQLException("登录凭证未写入 Access");
                }
                connection.commit();
                return token;
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }

    public Customer findCustomerByToken(String token) throws SQLException {
        if (token == null || !token.matches("[0-9a-f]{64}")) return null;
        String sql = "SELECT c.ACCOUNT, c.CNAME, t.EXPIRES_AT FROM T_LOGIN_TOKEN t "
                + "INNER JOIN T_CUSTOMER c ON t.ACCOUNT = c.ACCOUNT WHERE t.TOKEN = ?";
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement query = connection.prepareStatement(sql)) {
            query.setString(1, token);
            try (ResultSet rows = query.executeQuery()) {
                if (!rows.next()) return null;
                Timestamp expires = rows.getTimestamp("EXPIRES_AT");
                if (expires == null || expires.toInstant().isBefore(Instant.now())) {
                    deleteLoginToken(token);
                    return null;
                }
                return new Customer(rows.getString("ACCOUNT"), rows.getString("CNAME"));
            }
        }
    }

    public synchronized void deleteLoginToken(String token) throws SQLException {
        if (token == null || token.isEmpty()) return;
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement delete = connection.prepareStatement(
                     "DELETE FROM T_LOGIN_TOKEN WHERE TOKEN = ?")) {
            delete.setString(1, token);
            delete.executeUpdate();
        }
    }

    public synchronized void deleteTokensForAccount(String account) throws SQLException {
        if (account == null || account.isEmpty()) return;
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement delete = connection.prepareStatement(
                     "DELETE FROM T_LOGIN_TOKEN WHERE ACCOUNT = ?")) {
            delete.setString(1, account);
            delete.executeUpdate();
        }
    }

    public synchronized void purgeExpiredTokens() throws SQLException {
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement delete = connection.prepareStatement(
                     "DELETE FROM T_LOGIN_TOKEN WHERE EXPIRES_AT < ?")) {
            delete.setTimestamp(1, Timestamp.from(Instant.now()));
            delete.executeUpdate();
        }
    }

    public List<Customer> listMembers() throws SQLException {
        List<Customer> members = new ArrayList<>();
        String sql = "SELECT ACCOUNT, CNAME FROM T_CUSTOMER ORDER BY ACCOUNT";
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery(sql)) {
            while (rows.next()) {
                members.add(new Customer(rows.getString("ACCOUNT"), rows.getString("CNAME")));
            }
        }
        return members;
    }
}
