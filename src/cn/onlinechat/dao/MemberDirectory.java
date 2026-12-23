package cn.onlinechat.dao;

import cn.onlinechat.model.Customer;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public final class MemberDirectory {
    private MemberDirectory() { }

    public static List<Customer> list(String databasePath) throws SQLException {
        List<Customer> members = new ArrayList<>();
        String sql = "SELECT ACCOUNT, CNAME FROM T_CUSTOMER ORDER BY ACCOUNT";
        try (Connection connection = DriverManager.getConnection("jdbc:ucanaccess://" + databasePath);
             Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery(sql)) {
            while (rows.next()) {
                members.add(new Customer(rows.getString("ACCOUNT"), rows.getString("CNAME")));
            }
        }
        return members;
    }
}
