package cn.onlinechat.service.impl;

import cn.onlinechat.config.ChatConfig;
import cn.onlinechat.dao.RoomDao;
import cn.onlinechat.model.Customer;
import cn.onlinechat.model.Room;
import cn.onlinechat.service.PresenceService;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class PresenceServiceImpl implements PresenceService {
    private final ChatState state;
    private final RoomDao roomDao;
    private final Map<String, Customer> onlineByAccount = new LinkedHashMap<String, Customer>();
    private final Map<String, String> sessionAccount = new HashMap<String, String>();
    private final Map<String, String> accountToken = new HashMap<String, String>();
    private final Map<String, Long> displacedSessions = new LinkedHashMap<String, Long>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Long> eldest) {
            return size() > ChatConfig.MAX_DISPLACED_SESSIONS;
        }
    };

    public PresenceServiceImpl(ChatState state, RoomDao roomDao) {
        this.state = state;
        this.roomDao = roomDao;
    }

    @Override
    public List<String> join(String sessionId, Customer customer) {
        return join(sessionId, customer, null);
    }

    @Override
    public List<String> join(String sessionId, Customer customer, String token) {
        synchronized (state) {
            if (sessionAccount.containsKey(sessionId)) return Collections.emptyList();
            String account = customer.getAccount();
            boolean wasOnline = onlineByAccount.containsKey(account);
            List<String> displaced = new ArrayList<String>();
            long now = System.currentTimeMillis();
            Iterator<Map.Entry<String, String>> it = sessionAccount.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<String, String> entry = it.next();
                if (account.equals(entry.getValue()) && !sessionId.equals(entry.getKey())) {
                    String oldId = entry.getKey();
                    displaced.add(oldId);
                    it.remove();
                    displacedSessions.put(oldId, now);
                }
            }
            displacedSessions.remove(sessionId);
            onlineByAccount.put(account, customer);
            sessionAccount.put(sessionId, account);
            if (token != null && !token.isEmpty()) {
                accountToken.put(account, token);
            }
            if (!wasOnline) {
                initMissingReadCursors(account);
                addSystemSafe(Room.PUBLIC_NO, customer.getName() + " 上线了");
                emitPresenceToUserRooms(account, customer.getName() + " 上线了");
            }
            return displaced;
        }
    }

    @Override
    public boolean isSessionActive(String sessionId, String account) {
        synchronized (state) {
            return sessionId != null && account != null
                    && account.equals(sessionAccount.get(sessionId))
                    && onlineByAccount.containsKey(account);
        }
    }

    @Override
    public boolean isDisplaced(String sessionId) {
        synchronized (state) {
            if (sessionId == null) return false;
            Long at = displacedSessions.get(sessionId);
            if (at == null) return false;
            if (System.currentTimeMillis() - at > ChatConfig.DISPLACED_SESSION_MILLIS) {
                displacedSessions.remove(sessionId);
                return false;
            }
            return true;
        }
    }

    @Override
    public boolean restoreByToken(String sessionId, Customer customer, String token) {
        synchronized (state) {
            if (token == null || token.isEmpty()) return false;
            String account = customer.getAccount();
            if (onlineByAccount.containsKey(account)) {
                if (token.equals(accountToken.get(account))) {
                    sessionAccount.put(sessionId, account);
                    return true;
                }
                return false;
            }
            join(sessionId, customer, token);
            return true;
        }
    }

    @Override
    public void updateToken(String sessionId, String newToken) {
        synchronized (state) {
            String account = sessionAccount.get(sessionId);
            if (account != null && newToken != null && !newToken.isEmpty()) {
                accountToken.put(account, newToken);
            }
        }
    }

    private void initMissingReadCursors(String account) {
        try {
            Map<String, Integer> readIds = roomDao.listReadIds(account);
            if (!readIds.containsKey(Room.PUBLIC_NO)) {
                roomDao.initReadIfAbsent(Room.PUBLIC_NO, account, state.lastMessageId(Room.PUBLIC_NO));
            }
            for (String roomNo : roomDao.listUserRoomNos(account)) {
                if (!readIds.containsKey(roomNo)) {
                    roomDao.initReadIfAbsent(roomNo, account, state.lastMessageId(roomNo));
                }
            }
        } catch (SQLException ignored) {
            // 初始化已读游标失败不阻断登录。
        }
    }

    @Override
    public void leave(String sessionId) {
        synchronized (state) {
            String account = sessionAccount.remove(sessionId);
            if (account == null || sessionAccount.containsValue(account)) return;
            removeOnlineAccount(account);
        }
    }

    @Override
    public void logout(String sessionId) {
        synchronized (state) {
            String account = sessionAccount.remove(sessionId);
            if (account == null) return;
            sessionAccount.values().removeIf(account::equals);
            removeOnlineAccount(account);
        }
    }

    private void removeOnlineAccount(String account) {
        Customer customer = onlineByAccount.remove(account);
        accountToken.remove(account);
        if (customer != null) {
            addSystemSafe(Room.PUBLIC_NO, customer.getName() + " 下线了");
            emitPresenceToUserRooms(account, customer.getName() + " 下线了");
        }
    }

    private void emitPresenceToUserRooms(String account, String text) {
        try {
            for (String roomNo : roomDao.listUserRoomNos(account)) {
                state.addSystem(roomNo, text);
            }
        } catch (SQLException ignored) {
            // 上下线提示为临时状态，不阻断登录或退出。
        }
    }

    @Override
    public Customer member(String sessionId) {
        synchronized (state) {
            String account = sessionAccount.get(sessionId);
            Customer customer = account == null ? null : onlineByAccount.get(account);
            if (customer == null) throw new IllegalStateException("用户不在线");
            return customer;
        }
    }

    @Override
    public void updateProfile(String sessionId, Customer customer) {
        synchronized (state) {
            Customer existing = member(sessionId);
            if (!existing.getAccount().equals(customer.getAccount())) throw new IllegalStateException("用户不匹配");
            if (!existing.getName().equals(customer.getName())) {
                state.profileRenamed();
            }
            onlineByAccount.put(customer.getAccount(), customer);
        }
    }

    @Override
    public List<Customer> getOnlineUsers() {
        synchronized (state) {
            return Collections.unmodifiableList(new ArrayList<Customer>(onlineByAccount.values()));
        }
    }

    @Override
    public Set<String> getOnlineAccounts() {
        synchronized (state) {
            return new HashSet<>(onlineByAccount.keySet());
        }
    }

    @Override
    public boolean isAccountOnline(String account) {
        synchronized (state) {
            return onlineByAccount.containsKey(account);
        }
    }

    private void addSystemSafe(String roomNo, String text) {
        try {
            state.addSystem(roomNo, text);
        } catch (SQLException ignored) {
            // 不阻断会话状态更新。
        }
    }
}
