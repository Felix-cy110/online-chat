package cn.onlinechat.dao;

import cn.onlinechat.model.Customer;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import javax.sql.DataSource;

public class CustomerDao {
    private final DataSource dataSource;

    public CustomerDao(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public Customer authenticate(String account, String password) throws SQLException {
        String sql = "SELECT ACCOUNT, CNAME FROM T_CUSTOMER WHERE ACCOUNT = ? AND PASSWORD = ?";
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, account);
            statement.setString(2, password);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? new Customer(result.getString("ACCOUNT"), result.getString("CNAME")) : null;
            }
        }
    }
}
