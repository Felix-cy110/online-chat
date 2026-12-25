package cn.onlinechat.dao;

import cn.onlinechat.model.Customer;
import cn.onlinechat.model.DmConversation;
import cn.onlinechat.model.Room;

import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class DmDao {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final String jdbcUrl;

    public DmDao(String jdbcUrl) {
        this.jdbcUrl = jdbcUrl;
    }

    public synchronized DmConversation openOrCreate(String account1, String account2) throws SQLException {
        String a1 = account1 == null ? "" : account1.trim();
        String a2 = account2 == null ? "" : account2.trim();
        if (a1.isEmpty() || a2.isEmpty()) {
            throw new IllegalArgumentException("请选择私聊对象。");
        }
        if (a1.equals(a2)) {
            throw new IllegalArgumentException("不能与自己发起私聊。");
        }
        String userA = a1.compareTo(a2) < 0 ? a1 : a2;
        String userB = a1.compareTo(a2) < 0 ? a2 : a1;

        try (Connection connection = DriverManager.getConnection(jdbcUrl)) {
            connection.setAutoCommit(false);
            try {
                String targetName = findCustomerName(connection, a2);
                if (targetName == null) {
                    connection.rollback();
                    throw new IllegalArgumentException("目标用户不存在。");
                }
                DmConversation existing = findByPair(connection, userA, userB, a1);
                if (existing != null) {
                    connection.rollback();
                    return existing;
                }
                String dmNo = "";
                for (int i = 0; i < 100; i++) {
                    String candidate = Room.DM_PREFIX + String.format(Locale.ROOT, "%08x", RANDOM.nextInt());
                    if (!dmExists(connection, candidate)) {
                        dmNo = candidate;
                        break;
                    }
                }
                if (dmNo.isEmpty()) {
                    throw new SQLException("未能生成可用的私聊编号，请重试。");
                }
                Instant now = Instant.now();
                Timestamp ts = Timestamp.from(now);
                String insertSql = "INSERT INTO T_DM (DM_NO, USER_A, USER_B, CREATED_AT, LAST_MSG_ID, LAST_MSG_AT, "
                        + "USER_A_READ_ID, USER_B_READ_ID) VALUES (?, ?, ?, ?, 0, ?, 0, 0)";
                try (PreparedStatement insert = connection.prepareStatement(insertSql)) {
                    insert.setString(1, dmNo);
                    insert.setString(2, userA);
                    insert.setString(3, userB);
                    insert.setTimestamp(4, ts);
                    insert.setTimestamp(5, ts);
                    if (insert.executeUpdate() != 1) throw new SQLException("私聊会话未写入 Access");
                }
                connection.commit();
                return new DmConversation(dmNo, userA, userB, a2, targetName, now, 0, now, "", 0);
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }

    public DmConversation findByNoForViewer(String dmNo, String viewerAccount) throws SQLException {
        if (!Room.isDmNo(dmNo) || viewerAccount == null) return null;
        String sql = "SELECT d.DM_NO, d.USER_A, d.USER_B, d.CREATED_AT, d.LAST_MSG_ID, d.LAST_MSG_AT, "
                + "ca.CNAME AS NAME_A, cb.CNAME AS NAME_B "
                + "FROM (T_DM d LEFT JOIN T_CUSTOMER ca ON d.USER_A = ca.ACCOUNT) "
                + "LEFT JOIN T_CUSTOMER cb ON d.USER_B = cb.ACCOUNT "
                + "WHERE d.DM_NO = ?";
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement query = connection.prepareStatement(sql)) {
            query.setString(1, dmNo);
            try (ResultSet rows = query.executeQuery()) {
                if (!rows.next()) return null;
                String userA = rows.getString("USER_A");
                String userB = rows.getString("USER_B");
                if (!viewerAccount.equals(userA) && !viewerAccount.equals(userB)) return null;
                boolean viewerIsA = viewerAccount.equals(userA);
                String peerAccount = viewerIsA ? userB : userA;
                String peerName = viewerIsA ? rows.getString("NAME_B") : rows.getString("NAME_A");
                return new DmConversation(
                        rows.getString("DM_NO"),
                        userA,
                        userB,
                        peerAccount,
                        peerName,
                        rows.getTimestamp("CREATED_AT").toInstant(),
                        rows.getInt("LAST_MSG_ID"),
                        rows.getTimestamp("LAST_MSG_AT").toInstant(),
                        "",
                        0
                );
            }
        }
    }

    public List<Customer> listParticipants(String dmNo) throws SQLException {
        String sql = "SELECT d.USER_A, d.USER_B, ca.CNAME AS NAME_A, cb.CNAME AS NAME_B "
                + "FROM (T_DM d LEFT JOIN T_CUSTOMER ca ON d.USER_A = ca.ACCOUNT) "
                + "LEFT JOIN T_CUSTOMER cb ON d.USER_B = cb.ACCOUNT "
                + "WHERE d.DM_NO = ?";
        List<Customer> members = new ArrayList<>(2);
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement query = connection.prepareStatement(sql)) {
            query.setString(1, dmNo);
            try (ResultSet rows = query.executeQuery()) {
                if (rows.next()) {
                    String ua = rows.getString("USER_A");
                    String ub = rows.getString("USER_B");
                    String na = rows.getString("NAME_A");
                    String nb = rows.getString("NAME_B");
                    members.add(new Customer(ua, na == null ? ua : na));
                    members.add(new Customer(ub, nb == null ? ub : nb));
                }
            }
        }
        return members;
    }

    public synchronized void recordMessage(String dmNo, String senderAccount, int msgId, Instant sentAt) throws SQLException {
        Timestamp ts = Timestamp.from(sentAt);
        try (Connection connection = DriverManager.getConnection(jdbcUrl)) {
            String updateA = "UPDATE T_DM SET LAST_MSG_ID = ?, LAST_MSG_AT = ?, USER_A_READ_ID = ? "
                    + "WHERE DM_NO = ? AND USER_A = ?";
            try (PreparedStatement stmt = connection.prepareStatement(updateA)) {
                stmt.setInt(1, msgId);
                stmt.setTimestamp(2, ts);
                stmt.setInt(3, msgId);
                stmt.setString(4, dmNo);
                stmt.setString(5, senderAccount);
                if (stmt.executeUpdate() > 0) return;
            }
            String updateB = "UPDATE T_DM SET LAST_MSG_ID = ?, LAST_MSG_AT = ?, USER_B_READ_ID = ? "
                    + "WHERE DM_NO = ? AND USER_B = ?";
            try (PreparedStatement stmt = connection.prepareStatement(updateB)) {
                stmt.setInt(1, msgId);
                stmt.setTimestamp(2, ts);
                stmt.setInt(3, msgId);
                stmt.setString(4, dmNo);
                stmt.setString(5, senderAccount);
                stmt.executeUpdate();
            }
        }
    }

    public synchronized void markRead(String dmNo, String account, int msgId) throws SQLException {
        if (msgId <= 0 || !Room.isDmNo(dmNo) || account == null) return;
        try (Connection connection = DriverManager.getConnection(jdbcUrl)) {
            try (PreparedStatement stmt = connection.prepareStatement(
                    "UPDATE T_DM SET USER_A_READ_ID = ? WHERE DM_NO = ? AND USER_A = ? AND USER_A_READ_ID < ?")) {
                stmt.setInt(1, msgId);
                stmt.setString(2, dmNo);
                stmt.setString(3, account);
                stmt.setInt(4, msgId);
                if (stmt.executeUpdate() > 0) return;
            }
            try (PreparedStatement stmt = connection.prepareStatement(
                    "UPDATE T_DM SET USER_B_READ_ID = ? WHERE DM_NO = ? AND USER_B = ? AND USER_B_READ_ID < ?")) {
                stmt.setInt(1, msgId);
                stmt.setString(2, dmNo);
                stmt.setString(3, account);
                stmt.setInt(4, msgId);
                stmt.executeUpdate();
            }
        }
    }

    public List<DmConversation> listUserDms(String viewerAccount, String activeRoomNo) throws SQLException {
        String sql = "SELECT d.DM_NO, d.USER_A, d.USER_B, d.CREATED_AT, d.LAST_MSG_ID, d.LAST_MSG_AT, "
                + "d.USER_A_READ_ID, d.USER_B_READ_ID, "
                + "ca.CNAME AS NAME_A, cb.CNAME AS NAME_B, m.MSG_BODY AS LAST_MSG_BODY, "
                + "rec.MSG_ID AS LAST_RECALLED_ID "
                + "FROM (((T_DM d LEFT JOIN T_CUSTOMER ca ON d.USER_A = ca.ACCOUNT) "
                + "LEFT JOIN T_CUSTOMER cb ON d.USER_B = cb.ACCOUNT) "
                + "LEFT JOIN T_MESSAGE m ON d.LAST_MSG_ID = m.MSG_ID) "
                + "LEFT JOIN T_MESSAGE_RECALL rec ON d.LAST_MSG_ID = rec.MSG_ID "
                + "WHERE (d.USER_A = ? OR d.USER_B = ?) AND (d.LAST_MSG_ID > 0 OR d.DM_NO = ?) "
                + "ORDER BY d.LAST_MSG_AT DESC, d.DM_NO ASC";
        List<DmConversation> list = new ArrayList<>();
        String active = activeRoomNo == null ? "" : activeRoomNo;
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement query = connection.prepareStatement(sql)) {
            query.setString(1, viewerAccount);
            query.setString(2, viewerAccount);
            query.setString(3, active);
            try (ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    String dmNo = rows.getString("DM_NO");
                    String userA = rows.getString("USER_A");
                    String userB = rows.getString("USER_B");
                    boolean viewerIsA = viewerAccount.equals(userA);
                    String peerAccount = viewerIsA ? userB : userA;
                    String peerName = viewerIsA ? rows.getString("NAME_B") : rows.getString("NAME_A");
                    int lastMsgId = rows.getInt("LAST_MSG_ID");
                    int readId = viewerIsA ? rows.getInt("USER_A_READ_ID") : rows.getInt("USER_B_READ_ID");
                    int unread = 0;
                    if (lastMsgId > readId && !dmNo.equals(active)) {
                        unread = countUnread(connection, dmNo, readId, viewerAccount);
                    }
                    String lastBody = rows.getInt("LAST_RECALLED_ID") != 0
                            ? "[消息已撤回]"
                            : rows.getString("LAST_MSG_BODY");
                    list.add(new DmConversation(
                            dmNo,
                            userA,
                            userB,
                            peerAccount,
                            peerName,
                            rows.getTimestamp("CREATED_AT").toInstant(),
                            lastMsgId,
                            rows.getTimestamp("LAST_MSG_AT").toInstant(),
                            lastBody,
                            unread
                    ));
                }
            }
        }
        return list;
    }

    public List<DmConversation> listAllUserDms(String viewerAccount) throws SQLException {
        String sql = "SELECT d.DM_NO, d.USER_A, d.USER_B, d.CREATED_AT, d.LAST_MSG_ID, d.LAST_MSG_AT, "
                + "ca.CNAME AS NAME_A, cb.CNAME AS NAME_B "
                + "FROM (T_DM d LEFT JOIN T_CUSTOMER ca ON d.USER_A = ca.ACCOUNT) "
                + "LEFT JOIN T_CUSTOMER cb ON d.USER_B = cb.ACCOUNT "
                + "WHERE (d.USER_A = ? OR d.USER_B = ?) AND d.LAST_MSG_ID > 0 "
                + "ORDER BY d.LAST_MSG_AT DESC, d.DM_NO ASC";
        List<DmConversation> list = new ArrayList<>();
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement query = connection.prepareStatement(sql)) {
            query.setString(1, viewerAccount);
            query.setString(2, viewerAccount);
            try (ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    String userA = rows.getString("USER_A");
                    String userB = rows.getString("USER_B");
                    boolean viewerIsA = viewerAccount.equals(userA);
                    String peerAccount = viewerIsA ? userB : userA;
                    String peerName = viewerIsA ? rows.getString("NAME_B") : rows.getString("NAME_A");
                    list.add(new DmConversation(
                            rows.getString("DM_NO"),
                            userA,
                            userB,
                            peerAccount,
                            peerName,
                            rows.getTimestamp("CREATED_AT").toInstant(),
                            rows.getInt("LAST_MSG_ID"),
                            rows.getTimestamp("LAST_MSG_AT").toInstant(),
                            "",
                            0
                    ));
                }
            }
        }
        return list;
    }

    private int countUnread(Connection connection, String dmNo, int readId, String viewerAccount) throws SQLException {
        String sql = "SELECT COUNT(*) FROM (T_ROOM_MESSAGE rm "
                + "INNER JOIN T_MESSAGE m ON rm.MSG_ID = m.MSG_ID) "
                + "LEFT JOIN T_MESSAGE_RECALL rec ON m.MSG_ID = rec.MSG_ID "
                + "WHERE rm.ROOM_NO = ? AND rec.MSG_ID IS NULL AND rm.MSG_ID > ? AND m.SENDER_ACCOUNT <> ?";
        try (PreparedStatement query = connection.prepareStatement(sql)) {
            query.setString(1, dmNo);
            query.setInt(2, readId);
            query.setString(3, viewerAccount);
            try (ResultSet rows = query.executeQuery()) {
                return rows.next() ? rows.getInt(1) : 0;
            }
        }
    }

    private DmConversation findByPair(Connection connection, String userA, String userB, String viewerAccount) throws SQLException {
        String sql = "SELECT d.DM_NO, d.USER_A, d.USER_B, d.CREATED_AT, d.LAST_MSG_ID, d.LAST_MSG_AT, "
                + "ca.CNAME AS NAME_A, cb.CNAME AS NAME_B "
                + "FROM (T_DM d LEFT JOIN T_CUSTOMER ca ON d.USER_A = ca.ACCOUNT) "
                + "LEFT JOIN T_CUSTOMER cb ON d.USER_B = cb.ACCOUNT "
                + "WHERE d.USER_A = ? AND d.USER_B = ?";
        try (PreparedStatement query = connection.prepareStatement(sql)) {
            query.setString(1, userA);
            query.setString(2, userB);
            try (ResultSet rows = query.executeQuery()) {
                if (!rows.next()) return null;
                boolean viewerIsA = viewerAccount.equals(userA);
                String peerAccount = viewerIsA ? userB : userA;
                String peerName = viewerIsA ? rows.getString("NAME_B") : rows.getString("NAME_A");
                return new DmConversation(
                        rows.getString("DM_NO"),
                        userA,
                        userB,
                        peerAccount,
                        peerName,
                        rows.getTimestamp("CREATED_AT").toInstant(),
                        rows.getInt("LAST_MSG_ID"),
                        rows.getTimestamp("LAST_MSG_AT").toInstant(),
                        "",
                        0
                );
            }
        }
    }

    private boolean dmExists(Connection connection, String dmNo) throws SQLException {
        try (PreparedStatement query = connection.prepareStatement("SELECT DM_NO FROM T_DM WHERE DM_NO = ?")) {
            query.setString(1, dmNo);
            try (ResultSet rows = query.executeQuery()) {
                return rows.next();
            }
        }
    }

    private String findCustomerName(Connection connection, String account) throws SQLException {
        try (PreparedStatement query = connection.prepareStatement("SELECT CNAME FROM T_CUSTOMER WHERE ACCOUNT = ?")) {
            query.setString(1, account);
            try (ResultSet rows = query.executeQuery()) {
                return rows.next() ? rows.getString("CNAME") : null;
            }
        }
    }
}
