package cn.onlinechat.dao;

import cn.onlinechat.model.Customer;
import cn.onlinechat.model.Profile;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.DriverManager;

public class CustomerDao {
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

    public synchronized boolean saveProfile(Profile profile, String currentPassword, String newPassword) throws SQLException {
        String account = profile.account;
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
                    update.setString(1, profile.name);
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
                    update.setString(1, profile.bio);
                    update.setString(2, profile.department);
                    update.setString(3, profile.phone);
                    update.setString(4, profile.email);
                    update.setString(5, account);
                    if (update.executeUpdate() != 1) throw new SQLException("个人资料未能保存");
                }
                connection.commit();
                return true;
            } catch (SQLException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }
}
