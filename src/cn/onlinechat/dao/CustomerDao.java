package cn.onlinechat.dao;

import cn.onlinechat.model.Customer;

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
}
