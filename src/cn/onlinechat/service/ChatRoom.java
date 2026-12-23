package cn.onlinechat.service;

import cn.onlinechat.model.ChatMessage;
import cn.onlinechat.model.Customer;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ChatRoom {
    private static final int MAX_MESSAGES = 300;
    private final Map<String, Customer> online = new LinkedHashMap<String, Customer>();
    private final List<ChatMessage> messages = new ArrayList<ChatMessage>();

    public synchronized boolean join(String sessionId, Customer customer) {
        if (online.containsKey(sessionId)) return true;
        for (Customer existing : online.values()) {
            if (existing.getAccount().equals(customer.getAccount())) return false;
        }
        online.put(sessionId, customer);
        addSystem(customer.getName() + " 上线啦！");
        return true;
    }

    public synchronized void leave(String sessionId) {
        Customer customer = online.remove(sessionId);
        if (customer != null) addSystem(customer.getName() + " 下线啦！");
    }

    public synchronized void post(String sessionId, String text) {
        Customer customer = online.get(sessionId);
        if (customer != null) add(new ChatMessage(customer.getName(), text, Instant.now(), false));
    }

    public synchronized List<ChatMessage> getMessages() {
        return Collections.unmodifiableList(new ArrayList<ChatMessage>(messages));
    }

    public synchronized List<Customer> getOnlineUsers() {
        return Collections.unmodifiableList(new ArrayList<Customer>(online.values()));
    }

    private void addSystem(String text) {
        add(new ChatMessage("系统", text, Instant.now(), true));
    }

    private void add(ChatMessage message) {
        messages.add(message);
        if (messages.size() > MAX_MESSAGES) messages.remove(0);
    }
}
