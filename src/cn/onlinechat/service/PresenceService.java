package cn.onlinechat.service;

import cn.onlinechat.model.Customer;

import java.util.List;
import java.util.Set;

/**
 * 维护当前应用内的账号、在线会话及登录凭证之间的关系。
 * 主动登录使用 {@link #join(String, Customer, String)}，
 * 自动登录使用 {@link #restoreByToken(String, Customer, String)}。
 */
public interface PresenceService {
    /**
     * 登记在线用户，等同于调用三参数的 {@code join} 并传入空凭证。
     *
     * @param sessionId 新登录的会话标识
     * @param customer 已通过身份校验的用户
     * @return 同账号被替换的旧会话标识列表
     */
    List<String> join(String sessionId, Customer customer);

    /**
     * 主动登录时替换该账号的旧会话。仅在账号由离线转为在线时，
     * 尝试补齐缺失的已读游标并发送临时上线提示。
     *
     * @param sessionId 新登录的会话标识，重复登记同一标识时跳过
     * @param customer 已通过身份校验的用户
     * @param token 本次签发的登录凭证，非空时更新内存中的凭证
     * @return 需要调用方在容器中逐一注销的旧会话标识，无需注销时返回空列表
     */
    List<String> join(String sessionId, Customer customer, String token);

    /**
     * 核对会话与在线账号的绑定关系。
     *
     * @param sessionId 待检查的会话标识
     * @param account 会话中记录的账号
     * @return 该账号在线且仍绑定此会话时为 {@code true}
     */
    boolean isSessionActive(String sessionId, String account);

    /**
     * 判断旧会话是否因同账号再次登录而失效，供登录页区分失效原因。
     *
     * @param sessionId 客户端原先使用的会话标识
     * @return 仍保留有效的替换记录时为 {@code true}，记录过期或被淘汰后为 {@code false}
     */
    boolean isDisplaced(String sessionId);

    /**
     * 使用已验证的凭证恢复会话。账号已在线时仅允许相同凭证追加会话，
     * 保留现有会话。账号离线时按首次上线处理。
     *
     * @param sessionId 待绑定的会话标识
     * @param customer 由 {@link CustomerService#findCustomerByToken(String)} 查得的用户
     * @param token 查得该用户时使用的有效凭证
     * @return 绑定成功时为 {@code true}，凭证为空或与在线凭证不符时为 {@code false}
     */
    boolean restoreByToken(String sessionId, Customer customer, String token);

    /**
     * 将新签发的凭证同步到在线账号，供后续会话恢复时核对。
     *
     * @param sessionId 账号已绑定的会话标识，未绑定时跳过
     * @param newToken 已持久化的新凭证，空值不覆盖原有记录
     */
    void updateToken(String sessionId, String newToken);

    /**
     * 在会话销毁时解除该次绑定。仅当账号的最后一个会话离开时才触发下线。
     *
     * @param sessionId 已销毁的会话标识，重复清理无影响
     */
    void leave(String sessionId);

    /**
     * 主动退出时移除该账号的全部在线会话。调用方另行清理持久登录凭证和 Cookie。
     *
     * @param sessionId 发起退出的会话标识，未绑定时跳过
     */
    void logout(String sessionId);

    /**
     * 根据会话获取当前操作者的在线身份。
     *
     * @param sessionId 当前会话标识
     * @return 在线用户的账号和显示姓名
     * @throws IllegalStateException 会话未绑定账号或用户已离线
     */
    Customer member(String sessionId);

    /**
     * 将已保存的资料同步到在线用户列表。姓名变化时更新点赞版本，通知客户端刷新显示名。
     *
     * @param sessionId 编辑资料的会话标识
     * @param customer 保存后的用户信息
     * @throws IllegalStateException 用户已离线或资料账号与当前会话不匹配
     */
    void updateProfile(String sessionId, Customer customer);

    /**
     * 获取按账号去重的在线用户。
     *
     * @return 按上线顺序排列的只读快照
     */
    List<Customer> getOnlineUsers();

    /**
     * 获取在线账号，供调用方批量判断成员状态。
     *
     * @return 在线账号集合的副本，修改副本不会改变在线状态
     */
    Set<String> getOnlineAccounts();

    /**
     * 查询单个账号当前是否在线。
     *
     * @param account 待查询的账号
     * @return 该账号当前在线时为 {@code true}
     */
    boolean isAccountOnline(String account);
}
