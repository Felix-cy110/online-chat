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
}
