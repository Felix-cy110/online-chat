package cn.onlinechat.service;

import cn.onlinechat.model.Customer;

import java.util.List;
import java.util.Set;

public interface PresenceService {
    List<String> join(String sessionId, Customer customer);

    List<String> join(String sessionId, Customer customer, String token);

    boolean isSessionActive(String sessionId, String account);

    boolean isDisplaced(String sessionId);

    boolean restoreByToken(String sessionId, Customer customer, String token);

    void updateToken(String sessionId, String newToken);

    void leave(String sessionId);

    void logout(String sessionId);

    Customer member(String sessionId);

    void updateProfile(String sessionId, Customer customer);

    List<Customer> getOnlineUsers();

    Set<String> getOnlineAccounts();

    boolean isAccountOnline(String account);
}
