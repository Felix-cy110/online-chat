package cn.onlinechat.service.impl;

import cn.onlinechat.config.ChatConfig;
import cn.onlinechat.dao.MessageDao;
import cn.onlinechat.model.ChatMessage;
import cn.onlinechat.model.Room;

import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 在线会话、房间操作和消息写入使用同一把锁。调用方在 synchronized (state)
 * 内完成权限判断、数据库操作和状态更新，避免临时通知与持久消息争用同一编号。
 */
public final class ChatState {
    private final MessageDao messageDao;
    private int globalLastId;
    private final Map<String, RoomState> roomStates = new HashMap<String, RoomState>();

    private static final class RoomState {
        private int lastId;
        private int lastMessageId;
        private long likeVersion;
        private final List<ChatMessage> notices = new ArrayList<>();

        RoomState(int lastId) {
            this.lastId = lastId;
            this.lastMessageId = lastId;
        }
    }

    public ChatState(MessageDao messageDao) throws SQLException {
        this.messageDao = messageDao;
        this.globalLastId = messageDao.latestId();
        this.roomStates.put(Room.PUBLIC_NO, new RoomState(messageDao.latestId(Room.PUBLIC_NO)));
    }

    private RoomState room(String roomNo) throws SQLException {
        RoomState existing = roomStates.get(roomNo);
        if (existing == null) {
            existing = new RoomState(messageDao.latestId(roomNo));
            roomStates.put(roomNo, existing);
        }
        return existing;
    }

    int nextMessageId() {
        return globalLastId + 1;
    }

    void messageSaved(String roomNo, int id) throws SQLException {
        globalLastId = id;
        RoomState room = room(roomNo);
        room.lastId = id;
        room.lastMessageId = id;
    }

    int lastMessageId(String roomNo) throws SQLException {
        return room(roomNo).lastMessageId;
    }

    int latestId(String roomNo) throws SQLException {
        return room(roomNo).lastId;
    }

    long likeVersion(String roomNo) throws SQLException {
        return room(roomNo).likeVersion;
    }

    void bumpLikeVersion(String roomNo) throws SQLException {
        room(roomNo).likeVersion++;
    }

    void profileRenamed() {
        for (RoomState room : roomStates.values()) room.likeVersion++;
    }

    void removeRoom(String roomNo) {
        roomStates.remove(roomNo);
    }

    List<ChatMessage> notices(String roomNo) throws SQLException {
        RoomState room = room(roomNo);
        expireNotices(room);
        return Collections.unmodifiableList(room.notices);
    }

    void addSystem(String roomNo, String text) throws SQLException {
        RoomState s = room(roomNo);
        expireNotices(s);
        int id = ++globalLastId;
        s.lastId = id;
        s.notices.add(new ChatMessage(id, null, text, Instant.now()));
    }

    private void expireNotices(RoomState s) {
        Instant cutoff = Instant.now().minusSeconds(ChatConfig.NOTICE_SECONDS);
        s.notices.removeIf(notice -> notice.getSentAt().isBefore(cutoff));
    }
}
