package cn.onlinechat.dao;

import cn.onlinechat.model.Attachment;
import cn.onlinechat.model.Customer;
import cn.onlinechat.model.Room;
import cn.onlinechat.model.RoomRequest;

import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class RoomDao {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final String jdbcUrl;

    public RoomDao(String jdbcUrl) {
        this.jdbcUrl = jdbcUrl;
    }

    public static final class ApplyResult {
        public enum Outcome { SUBMITTED, ALREADY_MEMBER, ALREADY_PENDING, NOT_FOUND, CLOSED }
        public final Outcome outcome;
        public final Room room;

        public ApplyResult(Outcome outcome, Room room) {
            this.outcome = outcome;
            this.room = room;
        }
    }

    public Room findRoom(String roomNo) throws SQLException {
        if (Room.PUBLIC_NO.equals(roomNo)) return Room.publicRoom();
        try (Connection connection = DriverManager.getConnection(jdbcUrl)) {
            return findRoom(connection, roomNo);
        }
    }

    private Room findRoom(Connection connection, String roomNo) throws SQLException {
        if (Room.PUBLIC_NO.equals(roomNo)) return Room.publicRoom();
        String sql = "SELECT r.ROOM_NO, r.ROOM_NAME, r.OWNER_ACCOUNT, c.CNAME, r.CREATED_AT, r.ROOM_STATUS, "
                + "i.DESCRIPTION, i.ANNOUNCEMENT "
                + "FROM (T_ROOM r LEFT JOIN T_CUSTOMER c ON r.OWNER_ACCOUNT = c.ACCOUNT) "
                + "LEFT JOIN T_ROOM_INFO i ON r.ROOM_NO = i.ROOM_NO "
                + "WHERE r.ROOM_NO = ?";
        try (PreparedStatement query = connection.prepareStatement(sql)) {
            query.setString(1, roomNo);
            try (ResultSet rows = query.executeQuery()) {
                if (!rows.next()) return null;
                String ownerAccount = rows.getString("OWNER_ACCOUNT");
                String ownerName = rows.getString("CNAME");
                return new Room(
                        rows.getString("ROOM_NO"),
                        rows.getString("ROOM_NAME"),
                        ownerAccount,
                        ownerName == null ? ownerAccount : ownerName,
                        rows.getTimestamp("CREATED_AT").toInstant(),
                        rows.getString("ROOM_STATUS"),
                        rows.getString("DESCRIPTION"),
                        rows.getString("ANNOUNCEMENT")
                );
            }
        }
    }

    public boolean isMember(String roomNo, String account) throws SQLException {
        if (Room.PUBLIC_NO.equals(roomNo)) return true;
        try (Connection connection = DriverManager.getConnection(jdbcUrl)) {
            return isMember(connection, roomNo, account);
        }
    }

    private boolean isMember(Connection connection, String roomNo, String account) throws SQLException {
        if (Room.PUBLIC_NO.equals(roomNo)) return true;
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT ACCOUNT FROM T_ROOM_MEMBER WHERE ROOM_NO = ? AND ACCOUNT = ?")) {
            query.setString(1, roomNo);
            query.setString(2, account);
            try (ResultSet rows = query.executeQuery()) {
                return rows.next();
            }
        }
    }

    public String requestStatus(String roomNo, String account) throws SQLException {
        try (Connection connection = DriverManager.getConnection(jdbcUrl)) {
            return requestStatus(connection, roomNo, account);
        }
    }

    private String requestStatus(Connection connection, String roomNo, String account) throws SQLException {
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT REQ_STATUS FROM T_ROOM_REQUEST WHERE ROOM_NO = ? AND ACCOUNT = ?")) {
            query.setString(1, roomNo);
            query.setString(2, account);
            try (ResultSet rows = query.executeQuery()) {
                return rows.next() ? rows.getString("REQ_STATUS") : null;
            }
        }
    }

    public synchronized Room createRoom(String requestedNo, String name, String description, Customer owner) throws SQLException {
        String roomName = name == null ? "" : name.trim();
        if (roomName.isEmpty() || roomName.length() > 30) {
            throw new IllegalArgumentException("房间名称不能为空，且不能超过 30 个字符。");
        }
        String desc = description == null ? "" : description.replace("\r\n", "\n").trim();
        if (desc.length() > 200) {
            throw new IllegalArgumentException("房间简介不能超过 200 个字符。");
        }
        String customNo = requestedNo == null ? "" : requestedNo.trim();
        if (!customNo.isEmpty()) {
            if (!customNo.matches("[A-Za-z0-9]{4,12}")) {
                throw new IllegalArgumentException("房间号需为 4 到 12 位字母或数字。");
            }
            if (Room.PUBLIC_NO.equalsIgnoreCase(customNo) || "0".equals(customNo)) {
                throw new IllegalArgumentException("该房间号为系统保留，请换一个或留空自动生成。");
            }
        }
        Instant now = Instant.now();
        Timestamp ts = Timestamp.from(now);
        try (Connection connection = DriverManager.getConnection(jdbcUrl)) {
            connection.setAutoCommit(false);
            try {
                String roomNo = customNo;
                if (!roomNo.isEmpty()) {
                    if (roomExists(connection, roomNo)) {
                        throw new IllegalArgumentException("该房间号已被占用，请换一个或留空自动生成。");
                    }
                } else {
                    for (int i = 0; i < 100; i++) {
                        String candidate = String.valueOf(100000 + RANDOM.nextInt(900000));
                        if (!roomExists(connection, candidate)) {
                            roomNo = candidate;
                            break;
                        }
                    }
                    if (roomNo.isEmpty()) {
                        throw new SQLException("未能生成可用的房间号，请重试。");
                    }
                }
                try (PreparedStatement insertRoom = connection.prepareStatement(
                        "INSERT INTO T_ROOM (ROOM_NO, ROOM_NAME, OWNER_ACCOUNT, CREATED_AT, ROOM_STATUS) "
                                + "VALUES (?, ?, ?, ?, ?)")) {
                    insertRoom.setString(1, roomNo);
                    insertRoom.setString(2, roomName);
                    insertRoom.setString(3, owner.getAccount());
                    insertRoom.setTimestamp(4, ts);
                    insertRoom.setString(5, Room.STATUS_ACTIVE);
                    if (insertRoom.executeUpdate() != 1) throw new SQLException("房间未写入 Access");
                }
                if (!desc.isEmpty()) {
                    try (PreparedStatement insertInfo = connection.prepareStatement(
                            "INSERT INTO T_ROOM_INFO (ROOM_NO, DESCRIPTION, ANNOUNCEMENT) VALUES (?, ?, ?)")) {
                        insertInfo.setString(1, roomNo);
                        insertInfo.setString(2, desc);
                        insertInfo.setString(3, "");
                        if (insertInfo.executeUpdate() != 1) throw new SQLException("房间简介未写入 Access");
                    }
                }
                try (PreparedStatement insertMember = connection.prepareStatement(
                        "INSERT INTO T_ROOM_MEMBER (ROOM_NO, ACCOUNT, JOINED_AT) VALUES (?, ?, ?)")) {
                    insertMember.setString(1, roomNo);
                    insertMember.setString(2, owner.getAccount());
                    insertMember.setTimestamp(3, ts);
                    if (insertMember.executeUpdate() != 1) throw new SQLException("房主成员未写入 Access");
                }
                try (PreparedStatement insertRead = connection.prepareStatement(
                        "INSERT INTO T_ROOM_READ (ROOM_NO, ACCOUNT, LAST_READ_ID) VALUES (?, ?, 0)")) {
                    insertRead.setString(1, roomNo);
                    insertRead.setString(2, owner.getAccount());
                    insertRead.executeUpdate();
                }
                connection.commit();
                return new Room(roomNo, roomName, owner.getAccount(), owner.getName(), now, Room.STATUS_ACTIVE, desc, "");
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }

    public synchronized Room updateRoom(String roomNo, String ownerAccount, String name,
                                        String description, String announcement) throws SQLException {
        String roomName = name == null ? "" : name.trim();
        if (roomName.isEmpty() || roomName.length() > 30) {
            throw new IllegalArgumentException("房间名称不能为空，且不能超过 30 个字符。");
        }
        String desc = description == null ? "" : description.replace("\r\n", "\n").trim();
        if (desc.length() > 200) {
            throw new IllegalArgumentException("房间简介不能超过 200 个字符。");
        }
        String ann = announcement == null ? "" : announcement.replace("\r\n", "\n").trim();
        if (ann.length() > 500) {
            throw new IllegalArgumentException("房间公告不能超过 500 个字符。");
        }
        try (Connection connection = DriverManager.getConnection(jdbcUrl)) {
            connection.setAutoCommit(false);
            try {
                Room existing = findRoom(connection, roomNo);
                if (existing == null || !existing.isActive() || !existing.isOwner(ownerAccount)) {
                    connection.rollback();
                    throw new IllegalStateException("仅房主可以编辑未关闭的房间。");
                }
                try (PreparedStatement updateRoom = connection.prepareStatement(
                        "UPDATE T_ROOM SET ROOM_NAME = ? WHERE ROOM_NO = ?")) {
                    updateRoom.setString(1, roomName);
                    updateRoom.setString(2, roomNo);
                    if (updateRoom.executeUpdate() != 1) throw new SQLException("房间名称未能更新");
                }
                boolean hasInfo;
                try (PreparedStatement query = connection.prepareStatement(
                        "SELECT ROOM_NO FROM T_ROOM_INFO WHERE ROOM_NO = ?")) {
                    query.setString(1, roomNo);
                    try (ResultSet rows = query.executeQuery()) { hasInfo = rows.next(); }
                }
                String infoSql = hasInfo
                        ? "UPDATE T_ROOM_INFO SET DESCRIPTION = ?, ANNOUNCEMENT = ? WHERE ROOM_NO = ?"
                        : "INSERT INTO T_ROOM_INFO (DESCRIPTION, ANNOUNCEMENT, ROOM_NO) VALUES (?, ?, ?)";
                try (PreparedStatement saveInfo = connection.prepareStatement(infoSql)) {
                    saveInfo.setString(1, desc);
                    saveInfo.setString(2, ann);
                    saveInfo.setString(3, roomNo);
                    if (saveInfo.executeUpdate() != 1) throw new SQLException("房间信息未能保存");
                }
                connection.commit();
                return new Room(roomNo, roomName, existing.ownerAccount, existing.ownerName,
                        existing.createdAt, existing.status, desc, ann);
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }

    private boolean roomExists(Connection connection, String roomNo) throws SQLException {
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT ROOM_NO FROM T_ROOM WHERE ROOM_NO = ?")) {
            query.setString(1, roomNo);
            try (ResultSet rows = query.executeQuery()) {
                return rows.next();
            }
        }
    }

    public synchronized ApplyResult applyToJoin(String roomNo, Customer applicant) throws SQLException {
        try (Connection connection = DriverManager.getConnection(jdbcUrl)) {
            connection.setAutoCommit(false);
            try {
                Room room = findRoom(connection, roomNo);
                if (room == null) {
                    connection.rollback();
                    return new ApplyResult(ApplyResult.Outcome.NOT_FOUND, null);
                }
                if (!room.isActive()) {
                    connection.rollback();
                    return new ApplyResult(ApplyResult.Outcome.CLOSED, room);
                }
                if (isMember(connection, roomNo, applicant.getAccount())) {
                    connection.rollback();
                    return new ApplyResult(ApplyResult.Outcome.ALREADY_MEMBER, room);
                }
                String existingStatus = requestStatus(connection, roomNo, applicant.getAccount());
                if (RoomRequest.STATUS_PENDING.equals(existingStatus)) {
                    connection.rollback();
                    return new ApplyResult(ApplyResult.Outcome.ALREADY_PENDING, room);
                }
                Timestamp now = Timestamp.from(Instant.now());
                if (existingStatus != null) {
                    try (PreparedStatement update = connection.prepareStatement(
                            "UPDATE T_ROOM_REQUEST SET REQ_STATUS = ?, REQUESTED_AT = ?, HANDLED_AT = NULL "
                                    + "WHERE ROOM_NO = ? AND ACCOUNT = ?")) {
                        update.setString(1, RoomRequest.STATUS_PENDING);
                        update.setTimestamp(2, now);
                        update.setString(3, roomNo);
                        update.setString(4, applicant.getAccount());
                        update.executeUpdate();
                    }
                } else {
                    try (PreparedStatement insert = connection.prepareStatement(
                            "INSERT INTO T_ROOM_REQUEST (ROOM_NO, ACCOUNT, REQ_STATUS, REQUESTED_AT, HANDLED_AT) "
                                    + "VALUES (?, ?, ?, ?, NULL)")) {
                        insert.setString(1, roomNo);
                        insert.setString(2, applicant.getAccount());
                        insert.setString(3, RoomRequest.STATUS_PENDING);
                        insert.setTimestamp(4, now);
                        insert.executeUpdate();
                    }
                }
                connection.commit();
                return new ApplyResult(ApplyResult.Outcome.SUBMITTED, room);
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }

    public synchronized boolean cancelOrDismissRequest(String roomNo, String account) throws SQLException {
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement delete = connection.prepareStatement(
                     "DELETE FROM T_ROOM_REQUEST WHERE ROOM_NO = ? AND ACCOUNT = ? "
                             + "AND (REQ_STATUS = ? OR REQ_STATUS = ?)")) {
            delete.setString(1, roomNo);
            delete.setString(2, account);
            delete.setString(3, RoomRequest.STATUS_PENDING);
            delete.setString(4, RoomRequest.STATUS_REJECTED);
            return delete.executeUpdate() == 1;
        }
    }

    public synchronized Customer approveRequest(String roomNo, String ownerAccount, String targetAccount) throws SQLException {
        try (Connection connection = DriverManager.getConnection(jdbcUrl)) {
            connection.setAutoCommit(false);
            try {
                Room room = findRoom(connection, roomNo);
                if (room == null || !room.isActive() || !room.isOwner(ownerAccount)) {
                    connection.rollback();
                    throw new IllegalStateException("无权审批该房间申请");
                }
                String status = requestStatus(connection, roomNo, targetAccount);
                if (!RoomRequest.STATUS_PENDING.equals(status)) {
                    connection.rollback();
                    return null;
                }
                String cname = findCustomerName(connection, targetAccount);
                if (cname == null) {
                    try (PreparedStatement delete = connection.prepareStatement(
                            "DELETE FROM T_ROOM_REQUEST WHERE ROOM_NO = ? AND ACCOUNT = ?")) {
                        delete.setString(1, roomNo);
                        delete.setString(2, targetAccount);
                        delete.executeUpdate();
                    }
                    connection.commit();
                    return null;
                }
                Timestamp now = Timestamp.from(Instant.now());
                try (PreparedStatement update = connection.prepareStatement(
                        "UPDATE T_ROOM_REQUEST SET REQ_STATUS = ?, HANDLED_AT = ? WHERE ROOM_NO = ? AND ACCOUNT = ?")) {
                    update.setString(1, RoomRequest.STATUS_APPROVED);
                    update.setTimestamp(2, now);
                    update.setString(3, roomNo);
                    update.setString(4, targetAccount);
                    update.executeUpdate();
                }
                if (!isMember(connection, roomNo, targetAccount)) {
                    try (PreparedStatement insert = connection.prepareStatement(
                            "INSERT INTO T_ROOM_MEMBER (ROOM_NO, ACCOUNT, JOINED_AT) VALUES (?, ?, ?)")) {
                        insert.setString(1, roomNo);
                        insert.setString(2, targetAccount);
                        insert.setTimestamp(3, now);
                        insert.executeUpdate();
                    }
                }
                int maxMsgId = 0;
                try (PreparedStatement maxQuery = connection.prepareStatement(
                        "SELECT MAX(MSG_ID) FROM T_ROOM_MESSAGE WHERE ROOM_NO = ?")) {
                    maxQuery.setString(1, roomNo);
                    try (ResultSet rows = maxQuery.executeQuery()) {
                        if (rows.next()) maxMsgId = rows.getInt(1);
                    }
                }
                try (PreparedStatement deleteRead = connection.prepareStatement(
                        "DELETE FROM T_ROOM_READ WHERE ROOM_NO = ? AND ACCOUNT = ?")) {
                    deleteRead.setString(1, roomNo);
                    deleteRead.setString(2, targetAccount);
                    deleteRead.executeUpdate();
                }
                try (PreparedStatement insertRead = connection.prepareStatement(
                        "INSERT INTO T_ROOM_READ (ROOM_NO, ACCOUNT, LAST_READ_ID) VALUES (?, ?, ?)")) {
                    insertRead.setString(1, roomNo);
                    insertRead.setString(2, targetAccount);
                    insertRead.setInt(3, maxMsgId);
                    insertRead.executeUpdate();
                }
                connection.commit();
                return new Customer(targetAccount, cname);
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }

    public synchronized boolean rejectRequest(String roomNo, String ownerAccount, String targetAccount) throws SQLException {
        try (Connection connection = DriverManager.getConnection(jdbcUrl)) {
            Room room = findRoom(connection, roomNo);
            if (room == null || !room.isActive() || !room.isOwner(ownerAccount)) {
                throw new IllegalStateException("无权审批该房间申请");
            }
            try (PreparedStatement update = connection.prepareStatement(
                    "UPDATE T_ROOM_REQUEST SET REQ_STATUS = ?, HANDLED_AT = ? "
                            + "WHERE ROOM_NO = ? AND ACCOUNT = ? AND REQ_STATUS = ?")) {
                update.setString(1, RoomRequest.STATUS_REJECTED);
                update.setTimestamp(2, Timestamp.from(Instant.now()));
                update.setString(3, roomNo);
                update.setString(4, targetAccount);
                update.setString(5, RoomRequest.STATUS_PENDING);
                return update.executeUpdate() == 1;
            }
        }
    }

    public synchronized Customer kickMember(String roomNo, String ownerAccount, String targetAccount) throws SQLException {
        if (ownerAccount.equals(targetAccount)) {
            throw new IllegalArgumentException("房主不能移出自己。");
        }
        try (Connection connection = DriverManager.getConnection(jdbcUrl)) {
            connection.setAutoCommit(false);
            try {
                Room room = findRoom(connection, roomNo);
                if (room == null || !room.isActive() || !room.isOwner(ownerAccount)) {
                    connection.rollback();
                    throw new IllegalStateException("无权移出该房间成员");
                }
                int removed;
                try (PreparedStatement delete = connection.prepareStatement(
                        "DELETE FROM T_ROOM_MEMBER WHERE ROOM_NO = ? AND ACCOUNT = ?")) {
                    delete.setString(1, roomNo);
                    delete.setString(2, targetAccount);
                    removed = delete.executeUpdate();
                }
                if (removed == 0) {
                    connection.rollback();
                    return null;
                }
                String cname = findCustomerName(connection, targetAccount);
                if (cname == null) cname = targetAccount;
                Timestamp now = Timestamp.from(Instant.now());
                String existingStatus = requestStatus(connection, roomNo, targetAccount);
                if (existingStatus != null) {
                    try (PreparedStatement update = connection.prepareStatement(
                            "UPDATE T_ROOM_REQUEST SET REQ_STATUS = ?, HANDLED_AT = ? WHERE ROOM_NO = ? AND ACCOUNT = ?")) {
                        update.setString(1, RoomRequest.STATUS_KICKED);
                        update.setTimestamp(2, now);
                        update.setString(3, roomNo);
                        update.setString(4, targetAccount);
                        update.executeUpdate();
                    }
                } else {
                    try (PreparedStatement insert = connection.prepareStatement(
                            "INSERT INTO T_ROOM_REQUEST (ROOM_NO, ACCOUNT, REQ_STATUS, REQUESTED_AT, HANDLED_AT) "
                                    + "VALUES (?, ?, ?, ?, ?)")) {
                        insert.setString(1, roomNo);
                        insert.setString(2, targetAccount);
                        insert.setString(3, RoomRequest.STATUS_KICKED);
                        insert.setTimestamp(4, now);
                        insert.setTimestamp(5, now);
                        insert.executeUpdate();
                    }
                }
                try (PreparedStatement deleteRead = connection.prepareStatement(
                        "DELETE FROM T_ROOM_READ WHERE ROOM_NO = ? AND ACCOUNT = ?")) {
                    deleteRead.setString(1, roomNo);
                    deleteRead.setString(2, targetAccount);
                    deleteRead.executeUpdate();
                }
                connection.commit();
                return new Customer(targetAccount, cname);
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }

    public synchronized boolean leaveRoom(String roomNo, String account) throws SQLException {
        try (Connection connection = DriverManager.getConnection(jdbcUrl)) {
            connection.setAutoCommit(false);
            try {
                Room room = findRoom(connection, roomNo);
                if (room == null || !room.isActive()) {
                    connection.rollback();
                    throw new IllegalStateException("房间不存在或已注销");
                }
                if (room.isOwner(account)) {
                    connection.rollback();
                    throw new IllegalArgumentException("房主不能直接退出房间，如需结束请注销房间。");
                }
                int removed;
                try (PreparedStatement delete = connection.prepareStatement(
                        "DELETE FROM T_ROOM_MEMBER WHERE ROOM_NO = ? AND ACCOUNT = ?")) {
                    delete.setString(1, roomNo);
                    delete.setString(2, account);
                    removed = delete.executeUpdate();
                }
                try (PreparedStatement deleteReq = connection.prepareStatement(
                        "DELETE FROM T_ROOM_REQUEST WHERE ROOM_NO = ? AND ACCOUNT = ?")) {
                    deleteReq.setString(1, roomNo);
                    deleteReq.setString(2, account);
                    deleteReq.executeUpdate();
                }
                try (PreparedStatement deleteRead = connection.prepareStatement(
                        "DELETE FROM T_ROOM_READ WHERE ROOM_NO = ? AND ACCOUNT = ?")) {
                    deleteRead.setString(1, roomNo);
                    deleteRead.setString(2, account);
                    deleteRead.executeUpdate();
                }
                connection.commit();
                return removed == 1;
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }

    public synchronized List<Attachment> dissolveRoom(String roomNo, String ownerAccount) throws SQLException {
        try (Connection connection = DriverManager.getConnection(jdbcUrl)) {
            connection.setAutoCommit(false);
            try {
                Room room = findRoom(connection, roomNo);
                if (room == null || !room.isActive() || !room.isOwner(ownerAccount)) {
                    connection.rollback();
                    throw new IllegalArgumentException("仅房主可以注销未关闭的房间。");
                }
                List<Integer> msgIds = new ArrayList<>();
                List<Attachment> attachments = new ArrayList<>();
                String selectSql = "SELECT rm.MSG_ID, a.STORAGE_KEY, a.FILE_NAME, a.FILE_BYTES, a.MEDIA_TYPE "
                        + "FROM T_ROOM_MESSAGE rm LEFT JOIN T_ATTACHMENT a ON rm.MSG_ID = a.MSG_ID "
                        + "WHERE rm.ROOM_NO = ?";
                try (PreparedStatement query = connection.prepareStatement(selectSql)) {
                    query.setString(1, roomNo);
                    try (ResultSet rows = query.executeQuery()) {
                        while (rows.next()) {
                            msgIds.add(rows.getInt("MSG_ID"));
                            String key = rows.getString("STORAGE_KEY");
                            if (key != null) {
                                attachments.add(new Attachment(key, rows.getString("FILE_NAME"),
                                        rows.getInt("FILE_BYTES"), rows.getString("MEDIA_TYPE")));
                            }
                        }
                    }
                }
                if (!msgIds.isEmpty()) {
                    deleteByMsgIds(connection, "DELETE FROM T_MESSAGE_LIKE WHERE MSG_ID = ?", msgIds);
                    deleteByMsgIds(connection, "DELETE FROM T_MESSAGE_REPLY WHERE MSG_ID = ?", msgIds);
                    deleteByMsgIds(connection, "DELETE FROM T_MESSAGE_RECALL WHERE MSG_ID = ?", msgIds);
                    deleteByMsgIds(connection, "DELETE FROM T_MESSAGE_DELETE WHERE MSG_ID = ?", msgIds);
                    deleteByMsgIds(connection, "DELETE FROM T_ATTACHMENT WHERE MSG_ID = ?", msgIds);
                    deleteByMsgIds(connection, "DELETE FROM T_ROOM_MESSAGE WHERE MSG_ID = ?", msgIds);
                    deleteByMsgIds(connection, "DELETE FROM T_MESSAGE WHERE MSG_ID = ?", msgIds);
                }
                try (PreparedStatement deleteReqs = connection.prepareStatement(
                        "DELETE FROM T_ROOM_REQUEST WHERE ROOM_NO = ?")) {
                    deleteReqs.setString(1, roomNo);
                    deleteReqs.executeUpdate();
                }
                try (PreparedStatement deleteMembers = connection.prepareStatement(
                        "DELETE FROM T_ROOM_MEMBER WHERE ROOM_NO = ?")) {
                    deleteMembers.setString(1, roomNo);
                    deleteMembers.executeUpdate();
                }
                try (PreparedStatement deleteInfo = connection.prepareStatement(
                        "DELETE FROM T_ROOM_INFO WHERE ROOM_NO = ?")) {
                    deleteInfo.setString(1, roomNo);
                    deleteInfo.executeUpdate();
                }
                try (PreparedStatement deleteReads = connection.prepareStatement(
                        "DELETE FROM T_ROOM_READ WHERE ROOM_NO = ?")) {
                    deleteReads.setString(1, roomNo);
                    deleteReads.executeUpdate();
                }
                try (PreparedStatement closeRoom = connection.prepareStatement(
                        "UPDATE T_ROOM SET ROOM_STATUS = ? WHERE ROOM_NO = ?")) {
                    closeRoom.setString(1, Room.STATUS_CLOSED);
                    closeRoom.setString(2, roomNo);
                    closeRoom.executeUpdate();
                }
                connection.commit();
                return attachments;
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }

    private void deleteByMsgIds(Connection connection, String sql, List<Integer> msgIds) throws SQLException {
        try (PreparedStatement delete = connection.prepareStatement(sql)) {
            for (int msgId : msgIds) {
                delete.setInt(1, msgId);
                delete.executeUpdate();
            }
        }
    }

    private String findCustomerName(Connection connection, String account) throws SQLException {
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT CNAME FROM T_CUSTOMER WHERE ACCOUNT = ?")) {
            query.setString(1, account);
            try (ResultSet rows = query.executeQuery()) {
                return rows.next() ? rows.getString("CNAME") : null;
            }
        }
    }

    public List<Room> listUserRooms(String account) throws SQLException {
        String sql = "SELECT r.ROOM_NO, r.ROOM_NAME, r.OWNER_ACCOUNT, c.CNAME, r.CREATED_AT, r.ROOM_STATUS, "
                + "i.DESCRIPTION, i.ANNOUNCEMENT "
                + "FROM ((T_ROOM r INNER JOIN T_ROOM_MEMBER m ON r.ROOM_NO = m.ROOM_NO) "
                + "LEFT JOIN T_CUSTOMER c ON r.OWNER_ACCOUNT = c.ACCOUNT) "
                + "LEFT JOIN T_ROOM_INFO i ON r.ROOM_NO = i.ROOM_NO "
                + "WHERE m.ACCOUNT = ? AND r.ROOM_STATUS = ? "
                + "ORDER BY r.CREATED_AT DESC, r.ROOM_NO ASC";
        List<Room> rooms = new ArrayList<>();
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement query = connection.prepareStatement(sql)) {
            query.setString(1, account);
            query.setString(2, Room.STATUS_ACTIVE);
            try (ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    String ownerAccount = rows.getString("OWNER_ACCOUNT");
                    String ownerName = rows.getString("CNAME");
                    rooms.add(new Room(
                            rows.getString("ROOM_NO"),
                            rows.getString("ROOM_NAME"),
                            ownerAccount,
                            ownerName == null ? ownerAccount : ownerName,
                            rows.getTimestamp("CREATED_AT").toInstant(),
                            rows.getString("ROOM_STATUS"),
                            rows.getString("DESCRIPTION"),
                            rows.getString("ANNOUNCEMENT")
                    ));
                }
            }
        }
        return rooms;
    }

    public List<String> listUserRoomNos(String account) throws SQLException {
        String sql = "SELECT r.ROOM_NO FROM T_ROOM r INNER JOIN T_ROOM_MEMBER m ON r.ROOM_NO = m.ROOM_NO "
                + "WHERE m.ACCOUNT = ? AND r.ROOM_STATUS = ?";
        List<String> roomNos = new ArrayList<>();
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement query = connection.prepareStatement(sql)) {
            query.setString(1, account);
            query.setString(2, Room.STATUS_ACTIVE);
            try (ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    roomNos.add(rows.getString("ROOM_NO"));
                }
            }
        }
        return roomNos;
    }

    public List<Customer> listRoomMembers(String roomNo) throws SQLException {
        String sql = "SELECT m.ACCOUNT, c.CNAME FROM T_ROOM_MEMBER m "
                + "INNER JOIN T_CUSTOMER c ON m.ACCOUNT = c.ACCOUNT "
                + "WHERE m.ROOM_NO = ? ORDER BY m.JOINED_AT ASC, m.ACCOUNT ASC";
        List<Customer> members = new ArrayList<>();
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement query = connection.prepareStatement(sql)) {
            query.setString(1, roomNo);
            try (ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    members.add(new Customer(rows.getString("ACCOUNT"), rows.getString("CNAME")));
                }
            }
        }
        return members;
    }

    public List<RoomRequest> listPendingRequestsForRoom(String roomNo) throws SQLException {
        String sql = "SELECT req.ROOM_NO, r.ROOM_NAME, req.ACCOUNT, c.CNAME, req.REQ_STATUS, req.REQUESTED_AT "
                + "FROM (T_ROOM_REQUEST req INNER JOIN T_ROOM r ON req.ROOM_NO = r.ROOM_NO) "
                + "LEFT JOIN T_CUSTOMER c ON req.ACCOUNT = c.ACCOUNT "
                + "WHERE req.ROOM_NO = ? AND r.ROOM_STATUS = ? AND req.REQ_STATUS = ? "
                + "ORDER BY req.REQUESTED_AT ASC, req.ACCOUNT ASC";
        List<RoomRequest> requests = new ArrayList<>();
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement query = connection.prepareStatement(sql)) {
            query.setString(1, roomNo);
            query.setString(2, Room.STATUS_ACTIVE);
            query.setString(3, RoomRequest.STATUS_PENDING);
            try (ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    String acc = rows.getString("ACCOUNT");
                    String cname = rows.getString("CNAME");
                    requests.add(new RoomRequest(
                            rows.getString("ROOM_NO"),
                            rows.getString("ROOM_NAME"),
                            acc,
                            cname == null ? acc : cname,
                            rows.getString("REQ_STATUS"),
                            rows.getTimestamp("REQUESTED_AT").toInstant()
                    ));
                }
            }
        }
        return requests;
    }

    public Map<String, Integer> pendingRequestCountsForOwner(String ownerAccount) throws SQLException {
        String sql = "SELECT r.ROOM_NO, COUNT(*) AS CNT "
                + "FROM T_ROOM r INNER JOIN T_ROOM_REQUEST req ON r.ROOM_NO = req.ROOM_NO "
                + "WHERE r.OWNER_ACCOUNT = ? AND r.ROOM_STATUS = ? AND req.REQ_STATUS = ? "
                + "GROUP BY r.ROOM_NO";
        Map<String, Integer> counts = new HashMap<>();
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement query = connection.prepareStatement(sql)) {
            query.setString(1, ownerAccount);
            query.setString(2, Room.STATUS_ACTIVE);
            query.setString(3, RoomRequest.STATUS_PENDING);
            try (ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    counts.put(rows.getString("ROOM_NO"), rows.getInt("CNT"));
                }
            }
        }
        return counts;
    }

    public synchronized void markRead(String roomNo, String account, int msgId) throws SQLException {
        if (msgId < 0 || roomNo == null || account == null || Room.isDmNo(roomNo)) return;
        try (Connection connection = DriverManager.getConnection(jdbcUrl)) {
            try (PreparedStatement update = connection.prepareStatement(
                    "UPDATE T_ROOM_READ SET LAST_READ_ID = ? WHERE ROOM_NO = ? AND ACCOUNT = ? AND LAST_READ_ID < ?")) {
                update.setInt(1, msgId);
                update.setString(2, roomNo);
                update.setString(3, account);
                update.setInt(4, msgId);
                if (update.executeUpdate() > 0) return;
            }
            boolean exists;
            try (PreparedStatement query = connection.prepareStatement(
                    "SELECT LAST_READ_ID FROM T_ROOM_READ WHERE ROOM_NO = ? AND ACCOUNT = ?")) {
                query.setString(1, roomNo);
                query.setString(2, account);
                try (ResultSet rows = query.executeQuery()) {
                    exists = rows.next();
                }
            }
            if (!exists) {
                try (PreparedStatement insert = connection.prepareStatement(
                        "INSERT INTO T_ROOM_READ (ROOM_NO, ACCOUNT, LAST_READ_ID) VALUES (?, ?, ?)")) {
                    insert.setString(1, roomNo);
                    insert.setString(2, account);
                    insert.setInt(3, msgId);
                    insert.executeUpdate();
                }
            }
        }
    }

    public synchronized void initReadIfAbsent(String roomNo, String account, int msgId) throws SQLException {
        if (msgId < 0 || roomNo == null || account == null || Room.isDmNo(roomNo)) return;
        try (Connection connection = DriverManager.getConnection(jdbcUrl)) {
            try (PreparedStatement query = connection.prepareStatement(
                    "SELECT LAST_READ_ID FROM T_ROOM_READ WHERE ROOM_NO = ? AND ACCOUNT = ?")) {
                query.setString(1, roomNo);
                query.setString(2, account);
                try (ResultSet rows = query.executeQuery()) {
                    if (rows.next()) return;
                }
            }
            try (PreparedStatement insert = connection.prepareStatement(
                    "INSERT INTO T_ROOM_READ (ROOM_NO, ACCOUNT, LAST_READ_ID) VALUES (?, ?, ?)")) {
                insert.setString(1, roomNo);
                insert.setString(2, account);
                insert.setInt(3, msgId);
                insert.executeUpdate();
            }
        }
    }

    public Map<String, Integer> listReadIds(String account) throws SQLException {
        Map<String, Integer> readIds = new HashMap<>();
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement query = connection.prepareStatement(
                     "SELECT ROOM_NO, LAST_READ_ID FROM T_ROOM_READ WHERE ACCOUNT = ?")) {
            query.setString(1, account);
            try (ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    readIds.put(rows.getString("ROOM_NO"), rows.getInt("LAST_READ_ID"));
                }
            }
        }
        return readIds;
    }

    public int countUnread(String roomNo, int lastReadId, String viewerAccount) throws SQLException {
        boolean isPublic = Room.PUBLIC_NO.equals(roomNo);
        String sql = isPublic
                ? "SELECT COUNT(*) FROM (T_MESSAGE m "
                        + "LEFT JOIN T_ROOM_MESSAGE rm ON m.MSG_ID = rm.MSG_ID) "
                        + "LEFT JOIN T_MESSAGE_RECALL rec ON m.MSG_ID = rec.MSG_ID "
                        + "WHERE rm.ROOM_NO IS NULL AND rec.MSG_ID IS NULL AND m.MSG_ID > ? AND m.SENDER_ACCOUNT <> ?"
                : "SELECT COUNT(*) FROM (T_ROOM_MESSAGE rm "
                        + "INNER JOIN T_MESSAGE m ON rm.MSG_ID = m.MSG_ID) "
                        + "LEFT JOIN T_MESSAGE_RECALL rec ON m.MSG_ID = rec.MSG_ID "
                        + "WHERE rm.ROOM_NO = ? AND rec.MSG_ID IS NULL AND rm.MSG_ID > ? AND m.SENDER_ACCOUNT <> ?";
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement query = connection.prepareStatement(sql)) {
            int idx = 1;
            if (!isPublic) query.setString(idx++, roomNo);
            query.setInt(idx++, lastReadId);
            query.setString(idx, viewerAccount);
            try (ResultSet rows = query.executeQuery()) {
                return rows.next() ? rows.getInt(1) : 0;
            }
        }
    }

    public List<RoomRequest> listUserApplications(String account) throws SQLException {
        String sql = "SELECT req.ROOM_NO, r.ROOM_NAME, req.ACCOUNT, c.CNAME, req.REQ_STATUS, req.REQUESTED_AT "
                + "FROM (T_ROOM_REQUEST req INNER JOIN T_ROOM r ON req.ROOM_NO = r.ROOM_NO) "
                + "LEFT JOIN T_CUSTOMER c ON req.ACCOUNT = c.ACCOUNT "
                + "WHERE req.ACCOUNT = ? AND r.ROOM_STATUS = ? "
                + "AND (req.REQ_STATUS = ? OR req.REQ_STATUS = ?) "
                + "ORDER BY req.REQUESTED_AT DESC, req.ROOM_NO ASC";
        List<RoomRequest> apps = new ArrayList<>();
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement query = connection.prepareStatement(sql)) {
            query.setString(1, account);
            query.setString(2, Room.STATUS_ACTIVE);
            query.setString(3, RoomRequest.STATUS_PENDING);
            query.setString(4, RoomRequest.STATUS_REJECTED);
            try (ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    String acc = rows.getString("ACCOUNT");
                    String cname = rows.getString("CNAME");
                    apps.add(new RoomRequest(
                            rows.getString("ROOM_NO"),
                            rows.getString("ROOM_NAME"),
                            acc,
                            cname == null ? acc : cname,
                            rows.getString("REQ_STATUS"),
                            rows.getTimestamp("REQUESTED_AT").toInstant()
                    ));
                }
            }
        }
        return apps;
    }
}
