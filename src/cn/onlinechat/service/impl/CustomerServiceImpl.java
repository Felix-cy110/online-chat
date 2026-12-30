package cn.onlinechat.service.impl;

import cn.onlinechat.config.ChatConfig;
import cn.onlinechat.dao.CustomerDao;
import cn.onlinechat.exception.ValidationException;
import cn.onlinechat.model.Customer;
import cn.onlinechat.model.Profile;
import cn.onlinechat.service.CustomerService;

import java.sql.SQLException;
import java.time.Instant;
import java.util.List;

public final class CustomerServiceImpl implements CustomerService {
    private final CustomerDao customerDao;

    public CustomerServiceImpl(CustomerDao customerDao) {
        this.customerDao = customerDao;
    }

    @Override
    public Customer authenticate(String account, String password) throws SQLException {
        return customerDao.authenticate(account, password);
    }

    @Override
    public String issueLoginToken(String account) throws SQLException {
        return customerDao.issueLoginToken(account, Instant.now().plusSeconds(ChatConfig.LOGIN_TOKEN_SECONDS));
    }

    @Override
    public Customer findCustomerByToken(String token) throws SQLException {
        return customerDao.findCustomerByToken(token);
    }

    @Override
    public void deleteLoginToken(String token) throws SQLException {
        customerDao.deleteLoginToken(token);
    }

    @Override
    public void register(String account, String password, String name) throws SQLException {
        if (account.isEmpty() || password.trim().isEmpty() || name.isEmpty()) {
            throw new ValidationException("请填写账号、密码和姓名。");
        }
        if (account.length() > 40 || password.length() > 40 || name.length() > 40) {
            throw new ValidationException("账号、密码和姓名不能超过 40 个字符。");
        }
        if (!customerDao.register(account, password, name)) {
            throw new ValidationException("该账号已被注册，请换一个账号。");
        }
    }

    @Override
    public List<Customer> listMembers() throws SQLException {
        return customerDao.listMembers();
    }

    @Override
    public Profile profile(String account) throws SQLException {
        return customerDao.profile(account);
    }

    @Override
    public void saveProfile(Profile profile, String currentPassword, String newPassword, String confirmPassword)
            throws SQLException {
        if (profile.getName().isEmpty() || profile.getName().length() > 40) {
            throw new ValidationException("姓名不能为空，且不能超过 40 个字符。");
        }
        if (profile.getBio().length() > 500) {
            throw new ValidationException("个人简介不能超过 500 个字符。");
        }
        if (profile.getDepartment().length() > 60) {
            throw new ValidationException("部门不能超过 60 个字符。");
        }
        if (profile.getPhone().length() > 40) {
            throw new ValidationException("手机号不能超过 40 个字符。");
        }
        if (profile.getEmail().length() > 100) {
            throw new ValidationException("邮箱不能超过 100 个字符。");
        }
        if (!profile.getEmail().isEmpty() && !profile.getEmail().matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) {
            throw new ValidationException("请输入有效的邮箱地址，或留空。");
        }
        if (!newPassword.isEmpty() && currentPassword.isEmpty()) {
            throw new ValidationException("修改密码前，请输入当前密码。");
        }
        if (!newPassword.isEmpty() && (newPassword.trim().isEmpty()
                || newPassword.length() < 6 || newPassword.length() > 40)) {
            throw new ValidationException("新密码需要为 6 到 40 个字符，不能全为空格。");
        }
        if (!newPassword.equals(confirmPassword)) {
            throw new ValidationException("两次输入的新密码不一致。");
        }
        if (!customerDao.saveProfile(profile, currentPassword, newPassword)) {
            throw new ValidationException("当前密码不正确，请检查后重试。");
        }
    }
}
