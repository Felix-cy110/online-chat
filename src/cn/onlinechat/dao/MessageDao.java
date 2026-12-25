package cn.onlinechat.dao;

import cn.onlinechat.model.Attachment;
import cn.onlinechat.model.ChatMessage;
import cn.onlinechat.model.Customer;
import cn.onlinechat.model.Room;
import cn.onlinechat.model.SearchHit;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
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

    public static final class RecallResult {
        public final boolean changed;
        public final Attachment removedAttachment;

        public RecallResult(boolean changed, Attachment removedAttachment) {
            this.changed = changed;
            this.removedAttachment = removedAttachment;
        }
    }

    public static final class AroundResult {
        public final List<ChatMessage> messages;
        public final boolean hasOlder;
        public final boolean hasNewer;

        public AroundResult(List<ChatMessage> messages, boolean hasOlder, boolean hasNewer) {
            this.messages = messages;
            this.hasOlder = hasOlder;
            this.hasNewer = hasNewer;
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

    public ChatMessage.Quote quote(String roomNo, String viewerAccount, int id) throws SQLException {
        boolean isPublic = Room.PUBLIC_NO.equals(roomNo);
        String sql = "SELECT m.SENDER_NAME, m.MSG_BODY, rec.MSG_ID AS RECALLED_ID, del.MSG_ID AS DELETED_ID "
                + "FROM ((T_MESSAGE m LEFT JOIN T_ROOM_MESSAGE rm ON m.MSG_ID = rm.MSG_ID) "
                + "LEFT JOIN T_MESSAGE_RECALL rec ON m.MSG_ID = rec.MSG_ID) "
                + "LEFT JOIN T_MESSAGE_DELETE del ON m.MSG_ID = del.MSG_ID AND del.ACCOUNT = ? "
                + "WHERE m.MSG_ID = ? AND " + (isPublic ? "rm.ROOM_NO IS NULL" : "rm.ROOM_NO = ?");
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement query = connection.prepareStatement(sql)) {
            query.setString(1, viewerAccount);
            query.setInt(2, id);
            if (!isPublic) query.setString(3, roomNo);
            try (ResultSet rows = query.executeQuery()) {
                if (!rows.next() || rows.getInt("DELETED_ID") != 0) throw new IllegalArgumentException("原消息不存在");
                if (rows.getInt("RECALLED_ID") != 0) throw new IllegalArgumentException("该消息已撤回，无法回复。");
                return new ChatMessage.Quote(id, rows.getString("SENDER_NAME"), rows.getString("MSG_BODY"), false);
            }
        }
    }

    // 同一个账号对每条消息只有一个状态，重复提交不反转状态。
    public boolean setLike(String roomNo, int id, Customer customer, boolean liked) throws SQLException {
        boolean isPublic = Room.PUBLIC_NO.equals(roomNo);
        String sqlSelect = "SELECT l.ACCOUNT, rec.MSG_ID AS RECALLED_ID "
                + "FROM ((T_MESSAGE m LEFT JOIN T_ROOM_MESSAGE rm ON m.MSG_ID = rm.MSG_ID) "
                + "LEFT JOIN T_MESSAGE_RECALL rec ON m.MSG_ID = rec.MSG_ID) "
                + "LEFT JOIN T_MESSAGE_LIKE l ON m.MSG_ID = l.MSG_ID AND l.ACCOUNT = ? "
                + "WHERE m.MSG_ID = ? AND " + (isPublic ? "rm.ROOM_NO IS NULL" : "rm.ROOM_NO = ?");
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement query = connection.prepareStatement(sqlSelect)) {
            query.setString(1, customer.getAccount());
            query.setInt(2, id);
            if (!isPublic) query.setString(3, roomNo);
            try (ResultSet rows = query.executeQuery()) {
                if (!rows.next()) throw new IllegalArgumentException("原消息不存在");
                if (rows.getInt("RECALLED_ID") != 0) throw new IllegalArgumentException("该消息已撤回，无法点赞。");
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

    public synchronized RecallResult recall(String roomNo, int msgId, String actorAccount) throws SQLException {
        boolean isPublic = Room.PUBLIC_NO.equals(roomNo);
        String sqlCheck = "SELECT m.SENDER_ACCOUNT, rec.MSG_ID AS RECALLED_ID, "
                + "a.STORAGE_KEY, a.FILE_NAME, a.FILE_BYTES, a.MEDIA_TYPE "
                + "FROM ((T_MESSAGE m LEFT JOIN T_ROOM_MESSAGE rm ON m.MSG_ID = rm.MSG_ID) "
                + "LEFT JOIN T_MESSAGE_RECALL rec ON m.MSG_ID = rec.MSG_ID) "
                + "LEFT JOIN T_ATTACHMENT a ON m.MSG_ID = a.MSG_ID "
                + "WHERE m.MSG_ID = ? AND " + (isPublic ? "rm.ROOM_NO IS NULL" : "rm.ROOM_NO = ?");
        try (Connection connection = DriverManager.getConnection(jdbcUrl)) {
            connection.setAutoCommit(false);
            try {
                Attachment attachment;
                try (PreparedStatement query = connection.prepareStatement(sqlCheck)) {
                    query.setInt(1, msgId);
                    if (!isPublic) query.setString(2, roomNo);
                    try (ResultSet rows = query.executeQuery()) {
                        if (!rows.next()) {
                            connection.rollback();
                            throw new IllegalArgumentException("消息不存在。");
                        }
                        if (!actorAccount.equals(rows.getString("SENDER_ACCOUNT"))) {
                            connection.rollback();
                            throw new SecurityException("只能撤回自己发送的消息。");
                        }
                        if (rows.getInt("RECALLED_ID") != 0) {
                            connection.rollback();
                            return new RecallResult(false, null);
                        }
                        attachment = readAttachment(rows);
                    }
                }
                try (PreparedStatement insertRecall = connection.prepareStatement(
                        "INSERT INTO T_MESSAGE_RECALL (MSG_ID, RECALLED_BY, RECALLED_AT) VALUES (?, ?, ?)")) {
                    insertRecall.setInt(1, msgId);
                    insertRecall.setString(2, actorAccount);
                    insertRecall.setTimestamp(3, Timestamp.from(Instant.now()));
                    if (insertRecall.executeUpdate() != 1) throw new SQLException("撤回记录未写入 Access");
                }
                try (PreparedStatement clearBody = connection.prepareStatement(
                        "UPDATE T_MESSAGE SET MSG_BODY = '' WHERE MSG_ID = ?")) {
                    clearBody.setInt(1, msgId);
                    clearBody.executeUpdate();
                }
                try (PreparedStatement deleteLikes = connection.prepareStatement(
                        "DELETE FROM T_MESSAGE_LIKE WHERE MSG_ID = ?")) {
                    deleteLikes.setInt(1, msgId);
                    deleteLikes.executeUpdate();
                }
                if (attachment != null) {
                    try (PreparedStatement deleteAttachment = connection.prepareStatement(
                            "DELETE FROM T_ATTACHMENT WHERE MSG_ID = ?")) {
                        deleteAttachment.setInt(1, msgId);
                        deleteAttachment.executeUpdate();
                    }
                }
                connection.commit();
                return new RecallResult(true, attachment);
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }

    public synchronized boolean deleteForUser(String roomNo, int msgId, String account) throws SQLException {
        boolean isPublic = Room.PUBLIC_NO.equals(roomNo);
        String sqlCheck = "SELECT m.MSG_ID, del.MSG_ID AS DELETED_ID "
                + "FROM (T_MESSAGE m LEFT JOIN T_ROOM_MESSAGE rm ON m.MSG_ID = rm.MSG_ID) "
                + "LEFT JOIN T_MESSAGE_DELETE del ON m.MSG_ID = del.MSG_ID AND del.ACCOUNT = ? "
                + "WHERE m.MSG_ID = ? AND " + (isPublic ? "rm.ROOM_NO IS NULL" : "rm.ROOM_NO = ?");
        try (Connection connection = DriverManager.getConnection(jdbcUrl)) {
            try (PreparedStatement query = connection.prepareStatement(sqlCheck)) {
                query.setString(1, account);
                query.setInt(2, msgId);
                if (!isPublic) query.setString(3, roomNo);
                try (ResultSet rows = query.executeQuery()) {
                    if (!rows.next()) throw new IllegalArgumentException("消息不存在。");
                    if (rows.getInt("DELETED_ID") != 0) return false;
                }
            }
            try (PreparedStatement insert = connection.prepareStatement(
                    "INSERT INTO T_MESSAGE_DELETE (MSG_ID, ACCOUNT, DELETED_AT) VALUES (?, ?, ?)")) {
                insert.setInt(1, msgId);
                insert.setString(2, account);
                insert.setTimestamp(3, Timestamp.from(Instant.now()));
                return insert.executeUpdate() == 1;
            }
        }
    }

    public Map<Integer, Customer> recalls(String roomNo, int first, int last) throws SQLException {
        boolean isPublic = Room.PUBLIC_NO.equals(roomNo);
        String sql = isPublic
                ? "SELECT rec.MSG_ID, m.SENDER_ACCOUNT, c.CNAME, m.SENDER_NAME "
                        + "FROM ((T_MESSAGE_RECALL rec INNER JOIN T_MESSAGE m ON rec.MSG_ID = m.MSG_ID) "
                        + "LEFT JOIN T_CUSTOMER c ON m.SENDER_ACCOUNT = c.ACCOUNT) "
                        + "LEFT JOIN T_ROOM_MESSAGE rm ON rec.MSG_ID = rm.MSG_ID "
                        + "WHERE rm.ROOM_NO IS NULL AND rec.MSG_ID BETWEEN ? AND ? ORDER BY rec.MSG_ID"
                : "SELECT rec.MSG_ID, m.SENDER_ACCOUNT, c.CNAME, m.SENDER_NAME "
                        + "FROM ((T_MESSAGE_RECALL rec INNER JOIN T_ROOM_MESSAGE rm ON rec.MSG_ID = rm.MSG_ID) "
                        + "INNER JOIN T_MESSAGE m ON rec.MSG_ID = m.MSG_ID) "
                        + "LEFT JOIN T_CUSTOMER c ON m.SENDER_ACCOUNT = c.ACCOUNT "
                        + "WHERE rm.ROOM_NO = ? AND rec.MSG_ID BETWEEN ? AND ? ORDER BY rec.MSG_ID";
        Map<Integer, Customer> result = new LinkedHashMap<>();
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement query = connection.prepareStatement(sql)) {
            int idx = 1;
            if (!isPublic) query.setString(idx++, roomNo);
            query.setInt(idx++, first);
            query.setInt(idx, last);
            try (ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    String currentName = rows.getString("CNAME");
                    result.put(rows.getInt("MSG_ID"), new Customer(rows.getString("SENDER_ACCOUNT"),
                            currentName == null ? rows.getString("SENDER_NAME") : currentName));
                }
            }
        }
        return result;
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
    public List<ChatMessage> read(String roomNo, String viewerAccount, Integer cursor, boolean forward, int pageSize) throws SQLException {
        boolean isPublic = Room.PUBLIC_NO.equals(roomNo);
        String sql = "SELECT TOP " + (pageSize + 1) + " m.MSG_ID, m.SENDER_ACCOUNT, m.SENDER_NAME, c.CNAME, m.MSG_BODY, m.SENT_AT,"
                + " r.ORIGINAL_ID, o.SENDER_NAME AS QUOTED_NAME, o.MSG_BODY AS QUOTED_BODY,"
                + " rec.MSG_ID AS RECALLED_ID, orec.MSG_ID AS QUOTED_RECALLED_ID,"
                + " a.STORAGE_KEY, a.FILE_NAME, a.FILE_BYTES, a.MEDIA_TYPE"
                + " FROM (((((((T_MESSAGE m LEFT JOIN T_MESSAGE_REPLY r ON m.MSG_ID = r.MSG_ID)"
                + " LEFT JOIN T_MESSAGE o ON r.ORIGINAL_ID = o.MSG_ID)"
                + " LEFT JOIN T_MESSAGE_RECALL orec ON r.ORIGINAL_ID = orec.MSG_ID)"
                + " LEFT JOIN T_MESSAGE_RECALL rec ON m.MSG_ID = rec.MSG_ID)"
                + " LEFT JOIN T_ATTACHMENT a ON m.MSG_ID = a.MSG_ID)"
                + " LEFT JOIN T_CUSTOMER c ON m.SENDER_ACCOUNT = c.ACCOUNT)"
                + " LEFT JOIN T_ROOM_MESSAGE rm ON m.MSG_ID = rm.MSG_ID)"
                + " LEFT JOIN T_MESSAGE_DELETE del ON m.MSG_ID = del.MSG_ID AND del.ACCOUNT = ?"
                + " WHERE del.MSG_ID IS NULL AND " + (isPublic ? "rm.ROOM_NO IS NULL" : "rm.ROOM_NO = ?")
                + (cursor == null ? "" : forward ? " AND m.MSG_ID > ?" : " AND m.MSG_ID < ?")
                + (forward ? " ORDER BY m.MSG_ID ASC" : " ORDER BY m.MSG_ID DESC");
        List<ChatMessage> messages = new ArrayList<>();
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement query = connection.prepareStatement(sql)) {
            int idx = 1;
            query.setString(idx++, viewerAccount);
            if (!isPublic) query.setString(idx++, roomNo);
            if (cursor != null) query.setInt(idx, cursor);
            try (ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    String currentName = rows.getString("CNAME");
                    Customer sender = new Customer(rows.getString("SENDER_ACCOUNT"),
                            currentName == null ? rows.getString("SENDER_NAME") : currentName);
                    int original = rows.getInt("ORIGINAL_ID");
                    boolean recalled = rows.getInt("RECALLED_ID") != 0;
                    boolean quotedRecalled = rows.getInt("QUOTED_RECALLED_ID") != 0;
                    ChatMessage.Quote quote = original == 0 ? null : new ChatMessage.Quote(
                            original, rows.getString("QUOTED_NAME"), rows.getString("QUOTED_BODY"), quotedRecalled);
                    messages.add(new ChatMessage(rows.getInt("MSG_ID"), sender, rows.getString("MSG_BODY"),
                            rows.getTimestamp("SENT_AT").toInstant(), quote, readAttachment(rows), recalled));
                }
            }
        }
        return messages;
    }

    public AroundResult readAround(String roomNo, String viewerAccount, int targetId, int halfSize) throws SQLException {
        List<ChatMessage> beforeAndTarget = readSlice(roomNo, viewerAccount, targetId, "<=", false, halfSize + 1);
        boolean hasOlder = beforeAndTarget.size() > halfSize;
        if (hasOlder) beforeAndTarget.remove(halfSize);
        Collections.reverse(beforeAndTarget);

        List<ChatMessage> afterTarget = readSlice(roomNo, viewerAccount, targetId, ">", true, halfSize + 1);
        boolean hasNewer = afterTarget.size() > halfSize;
        if (hasNewer) afterTarget.remove(halfSize);

        beforeAndTarget.addAll(afterTarget);
        return new AroundResult(beforeAndTarget, hasOlder, hasNewer);
    }

    private List<ChatMessage> readSlice(String roomNo, String viewerAccount, int boundaryId,
                                        String op, boolean ascending, int limit) throws SQLException {
        boolean isPublic = Room.PUBLIC_NO.equals(roomNo);
        String sql = "SELECT TOP " + limit + " m.MSG_ID, m.SENDER_ACCOUNT, m.SENDER_NAME, c.CNAME, m.MSG_BODY, m.SENT_AT,"
                + " r.ORIGINAL_ID, o.SENDER_NAME AS QUOTED_NAME, o.MSG_BODY AS QUOTED_BODY,"
                + " rec.MSG_ID AS RECALLED_ID, orec.MSG_ID AS QUOTED_RECALLED_ID,"
                + " a.STORAGE_KEY, a.FILE_NAME, a.FILE_BYTES, a.MEDIA_TYPE"
                + " FROM (((((((T_MESSAGE m LEFT JOIN T_MESSAGE_REPLY r ON m.MSG_ID = r.MSG_ID)"
                + " LEFT JOIN T_MESSAGE o ON r.ORIGINAL_ID = o.MSG_ID)"
                + " LEFT JOIN T_MESSAGE_RECALL orec ON r.ORIGINAL_ID = orec.MSG_ID)"
                + " LEFT JOIN T_MESSAGE_RECALL rec ON m.MSG_ID = rec.MSG_ID)"
                + " LEFT JOIN T_ATTACHMENT a ON m.MSG_ID = a.MSG_ID)"
                + " LEFT JOIN T_CUSTOMER c ON m.SENDER_ACCOUNT = c.ACCOUNT)"
                + " LEFT JOIN T_ROOM_MESSAGE rm ON m.MSG_ID = rm.MSG_ID)"
                + " LEFT JOIN T_MESSAGE_DELETE del ON m.MSG_ID = del.MSG_ID AND del.ACCOUNT = ?"
                + " WHERE del.MSG_ID IS NULL AND " + (isPublic ? "rm.ROOM_NO IS NULL" : "rm.ROOM_NO = ?")
                + " AND m.MSG_ID " + op + " ?"
                + (ascending ? " ORDER BY m.MSG_ID ASC" : " ORDER BY m.MSG_ID DESC");
        List<ChatMessage> messages = new ArrayList<>();
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement query = connection.prepareStatement(sql)) {
            int idx = 1;
            query.setString(idx++, viewerAccount);
            if (!isPublic) query.setString(idx++, roomNo);
            query.setInt(idx, boundaryId);
            try (ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    String currentName = rows.getString("CNAME");
                    Customer sender = new Customer(rows.getString("SENDER_ACCOUNT"),
                            currentName == null ? rows.getString("SENDER_NAME") : currentName);
                    int original = rows.getInt("ORIGINAL_ID");
                    boolean recalled = rows.getInt("RECALLED_ID") != 0;
                    boolean quotedRecalled = rows.getInt("QUOTED_RECALLED_ID") != 0;
                    ChatMessage.Quote quote = original == 0 ? null : new ChatMessage.Quote(
                            original, rows.getString("QUOTED_NAME"), rows.getString("QUOTED_BODY"), quotedRecalled);
                    messages.add(new ChatMessage(rows.getInt("MSG_ID"), sender, rows.getString("MSG_BODY"),
                            rows.getTimestamp("SENT_AT").toInstant(), quote, readAttachment(rows), recalled));
                }
            }
        }
        return messages;
    }

    public SearchHit.SearchPage search(String viewerAccount, String keyword, boolean includePublic,
                                       Map<String, SearchHit.Channel> allowedChannels,
                                       Integer beforeId, int pageSize) throws SQLException {
        if (!includePublic && (allowedChannels == null || allowedChannels.isEmpty())) {
            return new SearchHit.SearchPage(Collections.emptyList(), false);
        }
        String escaped = keyword.toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        String pattern = "%" + escaped + "%";

        StringBuilder scopeClause = new StringBuilder();
        boolean hasChannels = allowedChannels != null && !allowedChannels.isEmpty();
        if (includePublic && hasChannels) {
            scopeClause.append("(rm.ROOM_NO IS NULL OR rm.ROOM_NO IN (");
            appendPlaceholders(scopeClause, allowedChannels.size());
            scopeClause.append("))");
        } else if (includePublic) {
            scopeClause.append("rm.ROOM_NO IS NULL");
        } else {
            scopeClause.append("rm.ROOM_NO IN (");
            appendPlaceholders(scopeClause, allowedChannels.size());
            scopeClause.append(")");
        }

        String sql = "SELECT TOP " + (pageSize + 1)
                + " m.MSG_ID, m.SENDER_ACCOUNT, m.SENDER_NAME, c.CNAME, m.MSG_BODY, m.SENT_AT, rm.ROOM_NO, a.FILE_NAME"
                + " FROM ((((T_MESSAGE m LEFT JOIN T_ROOM_MESSAGE rm ON m.MSG_ID = rm.MSG_ID)"
                + " LEFT JOIN T_CUSTOMER c ON m.SENDER_ACCOUNT = c.ACCOUNT)"
                + " LEFT JOIN T_ATTACHMENT a ON m.MSG_ID = a.MSG_ID)"
                + " LEFT JOIN T_MESSAGE_RECALL rec ON m.MSG_ID = rec.MSG_ID)"
                + " LEFT JOIN T_MESSAGE_DELETE del ON m.MSG_ID = del.MSG_ID AND del.ACCOUNT = ?"
                + " WHERE rec.MSG_ID IS NULL AND del.MSG_ID IS NULL"
                + " AND (LOWER(m.MSG_BODY) LIKE ? ESCAPE '\\'"
                + " OR (a.FILE_NAME IS NOT NULL AND LOWER(a.FILE_NAME) LIKE ? ESCAPE '\\'))"
                + " AND " + scopeClause
                + (beforeId == null ? "" : " AND m.MSG_ID < ?")
                + " ORDER BY m.MSG_ID DESC";

        List<SearchHit> hits = new ArrayList<>();
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement query = connection.prepareStatement(sql)) {
            int idx = 1;
            query.setString(idx++, viewerAccount);
            query.setString(idx++, pattern);
            query.setString(idx++, pattern);
            if (hasChannels) {
                for (String roomNo : allowedChannels.keySet()) {
                    query.setString(idx++, roomNo);
                }
            }
            if (beforeId != null) {
                query.setInt(idx, beforeId);
            }
            try (ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    String roomNo = rows.getString("ROOM_NO");
                    SearchHit.Channel channel;
                    if (roomNo == null) {
                        channel = new SearchHit.Channel(Room.PUBLIC_NO, "public", "公共聊天室");
                    } else {
                        channel = allowedChannels.get(roomNo);
                        if (channel == null) continue;
                    }
                    String currentName = rows.getString("CNAME");
                    Customer sender = new Customer(rows.getString("SENDER_ACCOUNT"),
                            currentName == null ? rows.getString("SENDER_NAME") : currentName);
                    hits.add(new SearchHit(
                            rows.getInt("MSG_ID"),
                            channel.roomNo,
                            channel.type,
                            channel.name,
                            sender,
                            rows.getString("MSG_BODY"),
                            rows.getString("FILE_NAME"),
                            rows.getTimestamp("SENT_AT").toInstant()
                    ));
                }
            }
        }
        boolean hasMore = hits.size() > pageSize;
        if (hasMore) hits.remove(pageSize);
        return new SearchHit.SearchPage(hits, hasMore);
    }

    private void appendPlaceholders(StringBuilder sql, int count) {
        for (int i = 0; i < count; i++) {
            if (i > 0) sql.append(", ");
            sql.append('?');
        }
    }
}
