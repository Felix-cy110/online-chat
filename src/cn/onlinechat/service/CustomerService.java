package cn.onlinechat.service;

import cn.onlinechat.exception.ValidationException;
import cn.onlinechat.model.Customer;
import cn.onlinechat.model.Profile;

import java.sql.SQLException;
import java.util.List;

public interface CustomerService {
    Customer authenticate(String account, String password) throws SQLException;

    String issueLoginToken(String account) throws SQLException;

    Customer findCustomerByToken(String token) throws SQLException;

    void deleteLoginToken(String token) throws SQLException;

    /** @throws ValidationException 资料不合规或账号已注册 */
    void register(String account, String password, String name) throws SQLException;

    List<Customer> listMembers() throws SQLException;

    Profile profile(String account) throws SQLException;

    /** @throws ValidationException 资料或密码校验失败 */
    void saveProfile(Profile profile, String currentPassword, String newPassword,
            String confirmPassword) throws SQLException;
}
