package cn.onlinechat.dao;

import cn.onlinechat.model.Attachment;
import cn.onlinechat.model.ChatMessage;
import cn.onlinechat.model.Customer;
import cn.onlinechat.model.Room;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class MessageDao {
    private final String jdbcUrl;

    public MessageDao(String jdbcUrl) {
        this.jdbcUrl = jdbcUrl;
    }

    public static final class RoomAttachment {
        public final Attachment attachment;
        public final String roomNo;

        public RoomAttachment(Attachment attachment, String roomNo) {
            this.attachment = attachment;
            this.roomNo = roomNo;
        }
    }

    public int latestId() throws SQLException {
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             Statement query = connection.createStatement();
             ResultSet rows = query.executeQuery("SELECT MAX(MSG_ID) FROM T_MESSAGE")) {
            return rows.next() ? rows.getInt(1) : 0;
        }
    }

    public int latestId(String roomNo) throws SQLException {
        if (Room.PUBLIC_NO.equals(roomNo)) {
            String sql = "SELECT MAX(m.MSG_ID) FROM T_MESSAGE m "
                    + "LEFT JOIN T_ROOM_MESSAGE rm ON m.MSG_ID = rm.MSG_ID "
                    + "WHERE rm.ROOM_NO IS NULL";
            try (Connection connection = DriverManager.getConnection(jdbcUrl);
                 Statement query = connection.createStatement();
                 ResultSet rows = query.executeQuery(sql)) {
                return rows.next() ? rows.getInt(1) : 0;
            }
        }
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement query = connection.prepareStatement(
                     "SELECT MAX(MSG_ID) FROM T_ROOM_MESSAGE WHERE ROOM_NO = ?")) {
            query.setString(1, roomNo);
            try (ResultSet rows = query.executeQuery()) {
                return rows.next() ? rows.getInt(1) : 0;
            }
        }
    }

    public void insert(String roomNo, ChatMessage message) throws SQLException {
        String sql = "INSERT INTO T_MESSAGE (MSG_ID, SENDER_ACCOUNT, SENDER_NAME, MSG_BODY, SENT_AT) VALUES (?, ?, ?, ?, ?)";
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement insert = connection.prepareStatement(sql)) {
            connection.setAutoCommit(false);
            try {
                insert.setInt(1, message.getId());
                insert.setString(2, message.getSender().getAccount());
                insert.setString(3, message.getSender().getName());
                insert.setString(4, message.getText());
                insert.setTimestamp(5, Timestamp.from(message.getSentAt()));
                if (insert.executeUpdate() != 1) throw new SQLException("消息未写入 Access");
                if (!Room.PUBLIC_NO.equals(roomNo)) {
                    try (PreparedStatement bind = connection.prepareStatement(
                            "INSERT INTO T_ROOM_MESSAGE (MSG_ID, ROOM_NO) VALUES (?, ?)")) {
                        bind.setInt(1, message.getId());
                        bind.setString(2, roomNo);
                        if (bind.executeUpdate() != 1) throw new SQLException("房间消息关联未写入 Access");
                    }
                }
                if (message.getQuote() != null) {
                    try (PreparedStatement link = connection.prepareStatement(
                            "INSERT INTO T_MESSAGE_REPLY (MSG_ID, ORIGINAL_ID) VALUES (?, ?)")) {
                        link.setInt(1, message.getId());
                        link.setInt(2, message.getQuote().id);
                        if (link.executeUpdate() != 1) throw new SQLException("回复未写入 Access");
                    }
                }
                Attachment file = message.getAttachment();
                if (file != null) {
                    try (PreparedStatement save = connection.prepareStatement(
                            "INSERT INTO T_ATTACHMENT (MSG_ID, STORAGE_KEY, FILE_NAME, FILE_BYTES, MEDIA_TYPE) VALUES (?, ?, ?, ?, ?)")) {
                        save.setInt(1, message.getId());
                        save.setString(2, file.key);
                        save.setString(3, file.name);
                        save.setInt(4, file.size);
                        save.setString(5, file.type);
                        if (save.executeUpdate() != 1) throw new SQLException("附件信息未写入 Access");
                    }
                }
                connection.commit();
            } catch (SQLException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }

    private Attachment readAttachment(ResultSet rows) throws SQLException {
        String key = rows.getString("STORAGE_KEY");
        return key == null ? null : new Attachment(key, rows.getString("FILE_NAME"),
                rows.getInt("FILE_BYTES"), rows.getString("MEDIA_TYPE"));
    }

    public RoomAttachment attachmentWithRoom(int id) throws SQLException {
        String sql = "SELECT a.STORAGE_KEY, a.FILE_NAME, a.FILE_BYTES, a.MEDIA_TYPE, rm.ROOM_NO "
                + "FROM T_ATTACHMENT a LEFT JOIN T_ROOM_MESSAGE rm ON a.MSG_ID = rm.MSG_ID "
                + "WHERE a.MSG_ID = ?";
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement query = connection.prepareStatement(sql)) {
            query.setInt(1, id);
            try (ResultSet rows = query.executeQuery()) {
                if (!rows.next()) return null;
                Attachment att = readAttachment(rows);
                if (att == null) return null;
                String roomNo = rows.getString("ROOM_NO");
                return new RoomAttachment(att, roomNo == null ? Room.PUBLIC_NO : roomNo);
            }
        }
    }

    public ChatMessage.Quote quote(String roomNo, int id) throws SQLException {
        boolean isPublic = Room.PUBLIC_NO.equals(roomNo);
        String sql = "SELECT m.SENDER_NAME, m.MSG_BODY "
                + "FROM T_MESSAGE m LEFT JOIN T_ROOM_MESSAGE rm ON m.MSG_ID = rm.MSG_ID "
                + "WHERE m.MSG_ID = ? AND " + (isPublic ? "rm.ROOM_NO IS NULL" : "rm.ROOM_NO = ?");
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement query = connection.prepareStatement(sql)) {
            query.setInt(1, id);
            if (!isPublic) query.setString(2, roomNo);
            try (ResultSet rows = query.executeQuery()) {
                if (!rows.next()) throw new IllegalArgumentException("原消息不存在");
                return new ChatMessage.Quote(id, rows.getString(1), rows.getString(2));
            }
        }
    }

    // 同一个账号对每条消息只有一个状态，重复提交不反转状态。
    public boolean setLike(String roomNo, int id, Customer customer, boolean liked) throws SQLException {
        boolean isPublic = Room.PUBLIC_NO.equals(roomNo);
        String sqlSelect = "SELECT l.ACCOUNT "
                + "FROM (T_MESSAGE m LEFT JOIN T_ROOM_MESSAGE rm ON m.MSG_ID = rm.MSG_ID) "
                + "LEFT JOIN T_MESSAGE_LIKE l ON m.MSG_ID = l.MSG_ID AND l.ACCOUNT = ? "
                + "WHERE m.MSG_ID = ? AND " + (isPublic ? "rm.ROOM_NO IS NULL" : "rm.ROOM_NO = ?");
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement query = connection.prepareStatement(sqlSelect)) {
            query.setString(1, customer.getAccount());
            query.setInt(2, id);
            if (!isPublic) query.setString(3, roomNo);
            try (ResultSet rows = query.executeQuery()) {
                if (!rows.next()) throw new IllegalArgumentException("原消息不存在");
                if ((rows.getString(1) != null) == liked) return false;
            }
            String sql = liked ? "INSERT INTO T_MESSAGE_LIKE (MSG_ID, ACCOUNT, CNAME) VALUES (?, ?, ?)"
                    : "DELETE FROM T_MESSAGE_LIKE WHERE MSG_ID = ? AND ACCOUNT = ?";
            try (PreparedStatement update = connection.prepareStatement(sql)) {
                update.setInt(1, id);
                update.setString(2, customer.getAccount());
                if (liked) update.setString(3, customer.getName());
                return update.executeUpdate() == 1;
            }
        }
    }

    public Map<Integer, List<Customer>> likes(String roomNo, int first, int last) throws SQLException {
        boolean isPublic = Room.PUBLIC_NO.equals(roomNo);
        String sql = isPublic
                ? "SELECT l.MSG_ID, l.ACCOUNT, c.CNAME, l.CNAME AS LIKED_NAME "
                        + "FROM (T_MESSAGE_LIKE l LEFT JOIN T_CUSTOMER c ON l.ACCOUNT = c.ACCOUNT) "
                        + "LEFT JOIN T_ROOM_MESSAGE rm ON l.MSG_ID = rm.MSG_ID "
                        + "WHERE rm.ROOM_NO IS NULL AND l.MSG_ID BETWEEN ? AND ? ORDER BY l.MSG_ID, l.ACCOUNT"
                : "SELECT l.MSG_ID, l.ACCOUNT, c.CNAME, l.CNAME AS LIKED_NAME "
                        + "FROM (T_MESSAGE_LIKE l INNER JOIN T_ROOM_MESSAGE rm ON l.MSG_ID = rm.MSG_ID) "
                        + "LEFT JOIN T_CUSTOMER c ON l.ACCOUNT = c.ACCOUNT "
                        + "WHERE rm.ROOM_NO = ? AND l.MSG_ID BETWEEN ? AND ? ORDER BY l.MSG_ID, l.ACCOUNT";
        Map<Integer, List<Customer>> result = new LinkedHashMap<>();
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement query = connection.prepareStatement(sql)) {
            int idx = 1;
            if (!isPublic) query.setString(idx++, roomNo);
            query.setInt(idx++, first);
            query.setInt(idx, last);
            try (ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    result.computeIfAbsent(rows.getInt(1), key -> new ArrayList<>())
                            .add(new Customer(rows.getString(2), rows.getString(3) == null ? rows.getString(4) : rows.getString(3)));
                }
            }
        }
        return result;
    }

    // 多读一条来判断是否还有下一页，游标严格排除上一页的边界。
    public List<ChatMessage> read(String roomNo, Integer cursor, boolean forward, int pageSize) throws SQLException {
        boolean isPublic = Room.PUBLIC_NO.equals(roomNo);
        String sql = "SELECT TOP " + (pageSize + 1) + " m.MSG_ID, m.SENDER_ACCOUNT, m.SENDER_NAME, c.CNAME, m.MSG_BODY, m.SENT_AT,"
                + " r.ORIGINAL_ID, o.SENDER_NAME AS QUOTED_NAME, o.MSG_BODY AS QUOTED_BODY"
                + ", a.STORAGE_KEY, a.FILE_NAME, a.FILE_BYTES, a.MEDIA_TYPE"
                + " FROM ((((T_MESSAGE m LEFT JOIN T_MESSAGE_REPLY r ON m.MSG_ID = r.MSG_ID)"
                + " LEFT JOIN T_MESSAGE o ON r.ORIGINAL_ID = o.MSG_ID)"
                + " LEFT JOIN T_ATTACHMENT a ON m.MSG_ID = a.MSG_ID)"
                + " LEFT JOIN T_CUSTOMER c ON m.SENDER_ACCOUNT = c.ACCOUNT)"
                + " LEFT JOIN T_ROOM_MESSAGE rm ON m.MSG_ID = rm.MSG_ID"
                + " WHERE " + (isPublic ? "rm.ROOM_NO IS NULL" : "rm.ROOM_NO = ?")
                + (cursor == null ? "" : forward ? " AND m.MSG_ID > ?" : " AND m.MSG_ID < ?")
                + (forward ? " ORDER BY m.MSG_ID ASC" : " ORDER BY m.MSG_ID DESC");
        List<ChatMessage> messages = new ArrayList<>();
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement query = connection.prepareStatement(sql)) {
            int idx = 1;
            if (!isPublic) query.setString(idx++, roomNo);
            if (cursor != null) query.setInt(idx, cursor);
            try (ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    String currentName = rows.getString("CNAME");
                    Customer sender = new Customer(rows.getString("SENDER_ACCOUNT"),
                            currentName == null ? rows.getString("SENDER_NAME") : currentName);
                    int original = rows.getInt("ORIGINAL_ID");
                    ChatMessage.Quote quote = original == 0 ? null : new ChatMessage.Quote(
                            original, rows.getString("QUOTED_NAME"), rows.getString("QUOTED_BODY"));
                    messages.add(new ChatMessage(rows.getInt("MSG_ID"), sender, rows.getString("MSG_BODY"),
                            rows.getTimestamp("SENT_AT").toInstant(), quote, readAttachment(rows)));
                }
            }
        }
        return messages;
    }
}
