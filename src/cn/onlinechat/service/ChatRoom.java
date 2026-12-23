package cn.onlinechat.service;

import cn.onlinechat.dao.MessageDao;
import cn.onlinechat.model.Attachment;
import cn.onlinechat.model.ChatMessage;
import cn.onlinechat.model.Customer;

import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ChatRoom {
    private final MessageDao dao;
    private final MessagePager pager;
    private int lastId;
    private long likeVersion;
    private final Map<String, Customer> online = new LinkedHashMap<String, Customer>();
    private final List<ChatMessage> notices = new ArrayList<>();

    public ChatRoom(MessageDao dao) throws SQLException {
        this.dao = dao;
        this.pager = new MessagePager(dao);
        this.lastId = dao.latestId();
    }

    public synchronized boolean join(String sessionId, Customer customer) {
        if (online.containsKey(sessionId)) return true;
        for (Customer existing : online.values()) {
            if (existing.getAccount().equals(customer.getAccount())) return false;
        }
        online.put(sessionId, customer);
        addSystem(customer.getName() + " 上线了");
        return true;
    }

    public synchronized void leave(String sessionId) {
        Customer customer = online.remove(sessionId);
        if (customer != null) addSystem(customer.getName() + " 下线了");
    }

    public synchronized void post(String sessionId, String text, ChatMessage.Quote quote, Attachment attachment) throws SQLException {
        // 消息与提示共用递增游标；只有 Access 写入成功才发布新消息。
        dao.insert(new ChatMessage(lastId + 1, member(sessionId), text, Instant.now(), quote, attachment));
        lastId++;
    }

    public Attachment attachment(int id) throws SQLException {
        return dao.attachment(id);
    }

    private Customer member(String sessionId) {
        Customer customer = online.get(sessionId);
        if (customer == null) throw new IllegalStateException("用户不在线");
        return customer;
    }

    public synchronized void updateProfile(String sessionId, Customer customer) {
        Customer existing = member(sessionId);
        if (!existing.getAccount().equals(customer.getAccount())) throw new IllegalStateException("用户不匹配");
        if (!existing.getName().equals(customer.getName())) likeVersion++;
        online.put(sessionId, customer);
    }

    public ChatMessage.Quote quote(int id) throws SQLException {
        return dao.quote(id);
    }

    public synchronized void setLike(String sessionId, int id, boolean liked) throws SQLException {
        if (dao.setLike(id, member(sessionId), liked)) likeVersion++;
    }

    public synchronized long getLikeVersion() { return likeVersion; }

    public synchronized Map<Integer, List<Customer>> likes(int first, int last) throws SQLException {
        return dao.likes(first, last);
    }

    public synchronized MessagePager.Page read(String before, String after) throws SQLException {
        expireNotices();
        return pager.read(before, after, lastId, notices);
    }

    public synchronized List<Customer> getOnlineUsers() {
        return Collections.unmodifiableList(new ArrayList<Customer>(online.values()));
    }

    private void addSystem(String text) {
        expireNotices();
        notices.add(new ChatMessage(++lastId, null, text, Instant.now()));
    }

    private void expireNotices() {
        Instant cutoff = Instant.now().minusSeconds(60);
        notices.removeIf(notice -> notice.getSentAt().isBefore(cutoff));
    }
}
