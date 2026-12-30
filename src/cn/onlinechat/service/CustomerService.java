package cn.onlinechat.service;

import cn.onlinechat.exception.ValidationException;
import cn.onlinechat.model.Customer;
import cn.onlinechat.model.Profile;

import java.sql.SQLException;
import java.util.List;

/**
 * 负责账号校验、持久登录凭证和个人资料。账号校验通过后，
 * 由调用方通过 {@link PresenceService} 登记在线会话。
 */
public interface CustomerService {
    /**
     * 校验账号和密码，不签发登录凭证。
     *
     * @param account 登录账号
     * @param password 用户输入的密码，保留首尾空格
     * @return 匹配的用户，账号不存在或密码不匹配时返回 {@code null}
     * @throws SQLException 查询账号失败
     */
    Customer authenticate(String account, String password) throws SQLException;

    /**
     * 为已验证的账号签发有效期为 30 天的登录凭证。签发成功后同账号的旧凭证失效。
     *
     * @param account 已通过身份校验的账号
     * @return 供客户端保存的新凭证
     * @throws SQLException 替换登录凭证失败
     */
    String issueLoginToken(String account) throws SQLException;

    /**
     * 校验持久登录凭证，查询到过期记录时一并删除。
     *
     * @param token 客户端提交的凭证，可为 {@code null}
     * @return 凭证关联的用户，凭证无效、过期或账号不存在时返回 {@code null}
     * @throws SQLException 查询用户或清理过期记录失败
     */
    Customer findCustomerByToken(String token) throws SQLException;

    /**
     * 注销指定的持久登录凭证。在线会话由 {@link PresenceService#logout(String)} 单独清理。
     *
     * @param token 待注销的凭证，空值或已失效的凭证可重复提交
     * @throws SQLException 删除凭证失败
     */
    void deleteLoginToken(String token) throws SQLException;

    /**
     * 注册新账号，三个字段均为必填项，各自最多 40 个字符。
     *
     * @param account 已去除首尾空格的账号
     * @param password 初始密码，不能全为空格
     * @param name 已去除首尾空格的显示姓名
     * @throws ValidationException 资料不合规或账号已注册
     * @throws SQLException 查询或写入账号失败
     */
    void register(String account, String password, String name) throws SQLException;

    /**
     * 获取完整的注册用户目录，包含离线用户。
     *
     * @return 按账号升序排列的用户列表
     * @throws SQLException 读取用户目录失败
     */
    List<Customer> listMembers() throws SQLException;

    /**
     * 读取账号及扩展资料，尚未填写的可选字段以空字符串返回。
     *
     * @param account 要查看的账号
     * @return 用户资料，账号不存在时返回 {@code null}
     * @throws SQLException 读取资料失败
     */
    Profile profile(String account) throws SQLException;

    /**
     * 一并保存姓名、扩展资料和可选的新密码。修改密码时校验当前密码，
     * 并在同一事务中撤销该账号原有的持久登录凭证。
     *
     * @param profile 待保存的资料，账号应取自当前登录用户
     * @param currentPassword 当前密码，仅修改密码时校验
     * @param newPassword 新密码，长度为 6 到 40 个字符，传空字符串表示保持原密码
     * @param confirmPassword 必须与新密码一致，不修改密码时也传空字符串
     * @throws ValidationException 资料或密码校验失败，可向用户展示异常信息
     * @throws SQLException 读写账号、资料或凭证失败
     */
    void saveProfile(Profile profile, String currentPassword, String newPassword,
            String confirmPassword) throws SQLException;
}
