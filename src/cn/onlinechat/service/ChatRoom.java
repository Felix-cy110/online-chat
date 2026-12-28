package cn.onlinechat.service;

import cn.onlinechat.dao.DmDao;
import cn.onlinechat.dao.MessageDao;
import cn.onlinechat.dao.RoomDao;
import cn.onlinechat.model.Attachment;
import cn.onlinechat.model.ChatMessage;
import cn.onlinechat.model.Customer;
import cn.onlinechat.model.DmConversation;
import cn.onlinechat.model.Room;
import cn.onlinechat.model.RoomRequest;
import cn.onlinechat.model.SearchHit;

import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ChatRoom {
    private final MessageDao messageDao;
    private final RoomDao roomDao;
    private final DmDao dmDao;
    private final MessagePager pager;
    private int globalLastId;
    private final Map<String, Customer> onlineByAccount = new LinkedHashMap<String, Customer>();
    private final Map<String, String> sessionAccount = new HashMap<String, String>();
    private static final long DISPLACED_TTL_MS = 2L * 60 * 60 * 1000;
    private final Map<String, String> accountToken = new HashMap<String, String>();
    private final Map<String, Long> displacedSessions = new LinkedHashMap<String, Long>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Long> eldest) {
            return size() > 500;
        }
    };
    private final Map<String, RoomState> roomStates = new HashMap<String, RoomState>();

    private static final class RoomState {
        int lastId;
        int lastMessageId;
        long likeVersion;
        final List<ChatMessage> notices = new ArrayList<>();

        RoomState(int lastId) {
            this.lastId = lastId;
            this.lastMessageId = lastId;
        }
    }

    public static final class AccessResult {
        public final boolean allowed;
        public final Room room;
        public final int httpStatus;
        public final String code;
        public final String message;

        private AccessResult(boolean allowed, Room room, int httpStatus, String code, String message) {
            this.allowed = allowed;
            this.room = room;
            this.httpStatus = httpStatus;
            this.code = code;
            this.message = message;
        }

        static AccessResult allow(Room room) {
            return new AccessResult(true, room, 200, "ok", "");
        }

        static AccessResult deny(Room room, int status, String code, String message) {
            return new AccessResult(false, room, status, code, message);
        }
    }

    public static final class RoomAccessException extends RuntimeException {
        public final AccessResult access;

        public RoomAccessException(AccessResult access) {
            super(access.message);
            this.access = access;
        }
    }

    public ChatRoom(MessageDao messageDao, RoomDao roomDao, DmDao dmDao) throws SQLException {
        this.messageDao = messageDao;
        this.roomDao = roomDao;
        this.dmDao = dmDao;
        this.pager = new MessagePager(messageDao);
        this.globalLastId = messageDao.latestId();
        this.roomStates.put(Room.PUBLIC_NO, new RoomState(messageDao.latestId(Room.PUBLIC_NO)));
    }

    public static String normalizeRoomNo(String roomNo) {
        if (roomNo == null) return Room.PUBLIC_NO;
        String trimmed = roomNo.trim();
        return trimmed.isEmpty() ? Room.PUBLIC_NO : trimmed;
    }

    private RoomState state(String roomNo) throws SQLException {
        RoomState existing = roomStates.get(roomNo);
        if (existing == null) {
            existing = new RoomState(messageDao.latestId(roomNo));
            roomStates.put(roomNo, existing);
        }
        return existing;
    }

    public synchronized AccessResult checkAccess(String rawRoomNo, String account) throws SQLException {
        String roomNo = normalizeRoomNo(rawRoomNo);
        if (Room.PUBLIC_NO.equals(roomNo)) return AccessResult.allow(Room.publicRoom());
        if (Room.isDmNo(roomNo)) {
            DmConversation dm = dmDao.findByNoForViewer(roomNo, account);
            if (dm == null) {
                return AccessResult.deny(null, 403, "dm_denied", "您无权访问该私聊会话或会话不存在。");
            }
            return AccessResult.allow(Room.dmRoom(dm.dmNo, new Customer(dm.peerAccount, dm.peerName), dm.createdAt));
        }
        Room room = roomDao.findRoom(roomNo);
        if (room == null) {
            return AccessResult.deny(null, 404, "not_found", "该房间不存在。");
        }
        if (!room.isActive()) {
            return AccessResult.deny(room, 410, "closed", "房间「" + room.name + "」已被房主注销。");
        }
        if (roomDao.isMember(roomNo, account)) {
            return AccessResult.allow(room);
        }
        String status = roomDao.requestStatus(roomNo, account);
        if (RoomRequest.STATUS_KICKED.equals(status)) {
            return AccessResult.deny(room, 403, "kicked", "您已被房主移出房间「" + room.name + "」。");
        }
        if (RoomRequest.STATUS_PENDING.equals(status)) {
            return AccessResult.deny(room, 403, "pending", "您对房间「" + room.name + "」的加入申请正在等待房主同意。");
        }
        return AccessResult.deny(room, 403, "denied", "您尚未加入房间「" + room.name + "」，请先申请加入。");
    }

    public synchronized Room requireAccess(String rawRoomNo, String account) throws SQLException {
        AccessResult result = checkAccess(rawRoomNo, account);
        if (!result.allowed) throw new RoomAccessException(result);
        return result.room;
    }

    private synchronized Room requireOwner(String rawRoomNo, String account) throws SQLException {
        String roomNo = normalizeRoomNo(rawRoomNo);
        if (Room.PUBLIC_NO.equals(roomNo)) {
            throw new RoomAccessException(AccessResult.deny(Room.publicRoom(), 403, "not_owner", "公共聊天室不支持该操作。"));
        }
        if (Room.isDmNo(roomNo)) {
            throw new RoomAccessException(AccessResult.deny(null, 403, "not_owner", "私聊会话不支持该操作。"));
        }
        Room room = roomDao.findRoom(roomNo);
        if (room == null) {
            throw new RoomAccessException(AccessResult.deny(null, 404, "not_found", "该房间不存在。"));
        }
        if (!room.isActive()) {
            throw new RoomAccessException(AccessResult.deny(room, 410, "closed", "房间「" + room.name + "」已被房主注销。"));
        }
        if (!room.isOwner(account)) {
            throw new RoomAccessException(AccessResult.deny(room, 403, "not_owner", "仅房主可以执行该操作。"));
        }
        return room;
    }

    public synchronized List<String> join(String sessionId, Customer customer) {
        return join(sessionId, customer, null);
    }

    public synchronized List<String> join(String sessionId, Customer customer, String token) {
        if (sessionAccount.containsKey(sessionId)) return Collections.emptyList();
        String account = customer.getAccount();
        boolean wasOnline = onlineByAccount.containsKey(account);
        List<String> displaced = new ArrayList<String>();
        long now = System.currentTimeMillis();
        java.util.Iterator<Map.Entry<String, String>> it = sessionAccount.entrySet().iterator();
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

    public synchronized boolean isSessionActive(String sessionId, String account) {
        return sessionId != null && account != null
                && account.equals(sessionAccount.get(sessionId))
                && onlineByAccount.containsKey(account);
    }

    public synchronized boolean isDisplaced(String sessionId) {
        if (sessionId == null) return false;
        Long at = displacedSessions.get(sessionId);
        if (at == null) return false;
        if (System.currentTimeMillis() - at > DISPLACED_TTL_MS) {
            displacedSessions.remove(sessionId);
            return false;
        }
        return true;
    }

    public synchronized boolean restoreByToken(String sessionId, Customer customer, String token) {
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

    public synchronized void updateToken(String sessionId, String newToken) {
        String account = sessionAccount.get(sessionId);
        if (account != null && newToken != null && !newToken.isEmpty()) {
            accountToken.put(account, newToken);
        }
    }

    private void initMissingReadCursors(String account) {
        try {
            Map<String, Integer> readIds = roomDao.listReadIds(account);
            if (!readIds.containsKey(Room.PUBLIC_NO)) {
                roomDao.initReadIfAbsent(Room.PUBLIC_NO, account, state(Room.PUBLIC_NO).lastMessageId);
            }
            for (String roomNo : roomDao.listUserRoomNos(account)) {
                if (!readIds.containsKey(roomNo)) {
                    roomDao.initReadIfAbsent(roomNo, account, state(roomNo).lastMessageId);
                }
            }
        } catch (SQLException ignored) {
            // 初始化已读游标失败不阻断登录。
        }
    }

    public synchronized void leave(String sessionId) {
        String account = sessionAccount.remove(sessionId);
        if (account == null || sessionAccount.containsValue(account)) return;
        removeOnlineAccount(account);
    }

    public synchronized void logout(String sessionId) {
        String account = sessionAccount.remove(sessionId);
        if (account == null) return;
        sessionAccount.values().removeIf(account::equals);
        removeOnlineAccount(account);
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
                addSystem(roomNo, text);
            }
        } catch (SQLException ignored) {
            // 上下线提示为临时状态，不阻断登录或退出。
        }
    }

    public synchronized void post(String sessionId, String rawRoomNo, String text,
                                  ChatMessage.Quote quote, Attachment attachment) throws SQLException {
        String roomNo = normalizeRoomNo(rawRoomNo);
        Customer sender = member(sessionId);
        requireAccess(roomNo, sender.getAccount());
        // 全局递增消息编号；只有 Access 写入成功才推进游标。
        int nextId = globalLastId + 1;
        Instant now = Instant.now();
        messageDao.insert(roomNo, new ChatMessage(nextId, sender, text, now, quote, attachment));
        globalLastId = nextId;
        RoomState s = state(roomNo);
        s.lastId = nextId;
        s.lastMessageId = nextId;
        if (Room.isDmNo(roomNo)) {
            dmDao.recordMessage(roomNo, sender.getAccount(), nextId, now);
        } else {
            roomDao.markRead(roomNo, sender.getAccount(), nextId);
        }
    }

    public synchronized Attachment attachment(int id, String account) throws SQLException {
        MessageDao.RoomAttachment found = messageDao.attachmentWithRoom(id);
        if (found == null) return null;
        requireAccess(found.roomNo, account);
        return found.attachment;
    }

    private Customer member(String sessionId) {
        String account = sessionAccount.get(sessionId);
        Customer customer = account == null ? null : onlineByAccount.get(account);
        if (customer == null) throw new IllegalStateException("用户不在线");
        return customer;
    }

    public synchronized void updateProfile(String sessionId, Customer customer) {
        Customer existing = member(sessionId);
        if (!existing.getAccount().equals(customer.getAccount())) throw new IllegalStateException("用户不匹配");
        if (!existing.getName().equals(customer.getName())) {
            for (RoomState s : roomStates.values()) s.likeVersion++;
        }
        onlineByAccount.put(customer.getAccount(), customer);
    }

    public synchronized ChatMessage.Quote quote(String rawRoomNo, String account, int id) throws SQLException {
        String roomNo = normalizeRoomNo(rawRoomNo);
        requireAccess(roomNo, account);
        return messageDao.quote(roomNo, account, id);
    }

    public synchronized void recallMessage(String sessionId, String rawRoomNo, int id, AttachmentStore store) throws SQLException {
        String roomNo = normalizeRoomNo(rawRoomNo);
        Customer actor = member(sessionId);
        requireAccess(roomNo, actor.getAccount());
        MessageDao.RecallResult result = messageDao.recall(roomNo, id, actor.getAccount());
        if (result.changed) {
            state(roomNo).likeVersion++;
            if (store != null && result.removedAttachment != null) {
                store.deleteQuietly(result.removedAttachment);
            }
        }
    }

    public synchronized void deleteMessageForViewer(String sessionId, String rawRoomNo, int id) throws SQLException {
        String roomNo = normalizeRoomNo(rawRoomNo);
        Customer viewer = member(sessionId);
        requireAccess(roomNo, viewer.getAccount());
        messageDao.deleteForUser(roomNo, id, viewer.getAccount());
    }

    public synchronized Map<Integer, Customer> recalls(String rawRoomNo, int first, int last) throws SQLException {
        return messageDao.recalls(normalizeRoomNo(rawRoomNo), first, last);
    }

    public synchronized void setLike(String sessionId, String rawRoomNo, int id, boolean liked) throws SQLException {
        String roomNo = normalizeRoomNo(rawRoomNo);
        Customer viewer = member(sessionId);
        requireAccess(roomNo, viewer.getAccount());
        if (messageDao.setLike(roomNo, id, viewer, liked)) state(roomNo).likeVersion++;
    }

    public synchronized long getLikeVersion(String rawRoomNo) throws SQLException {
        return state(normalizeRoomNo(rawRoomNo)).likeVersion;
    }

    public synchronized Map<Integer, List<Customer>> likes(String rawRoomNo, int first, int last) throws SQLException {
        return messageDao.likes(normalizeRoomNo(rawRoomNo), first, last);
    }

    public synchronized MessagePager.Page read(String rawRoomNo, String account, String before, String after) throws SQLException {
        String roomNo = normalizeRoomNo(rawRoomNo);
        requireAccess(roomNo, account);
        RoomState s = state(roomNo);
        expireNotices(s);
        MessagePager.Page page = pager.read(roomNo, account, before, after, s.lastId, s.notices);
        if (before == null) {
            int readUpTo = page.hasNewer && !page.messages.isEmpty()
                    ? page.messages.get(page.messages.size() - 1).getId()
                    : s.lastMessageId;
            if (Room.isDmNo(roomNo)) {
                if (readUpTo > 0) dmDao.markRead(roomNo, account, readUpTo);
            } else {
                roomDao.markRead(roomNo, account, Math.max(0, readUpTo));
            }
        }
        return page;
    }

    public synchronized MessagePager.Page readAround(String rawRoomNo, String account, int targetId) throws SQLException {
        String roomNo = normalizeRoomNo(rawRoomNo);
        requireAccess(roomNo, account);
        RoomState s = state(roomNo);
        MessagePager.Page page = pager.readAround(roomNo, account, targetId, s.lastId);
        if (!page.hasNewer && s.lastMessageId > 0) {
            if (Room.isDmNo(roomNo)) {
                dmDao.markRead(roomNo, account, s.lastMessageId);
            } else {
                roomDao.markRead(roomNo, account, s.lastMessageId);
            }
        }
        return page;
    }

    public SearchHit.SearchPage searchMessages(String viewerAccount, String rawQuery, String rawScope, Integer beforeId) throws SQLException {
        String query = rawQuery == null ? "" : rawQuery.trim();
        if (query.isEmpty()) {
            return new SearchHit.SearchPage(Collections.emptyList(), false);
        }
        if (query.length() > 100) query = query.substring(0, 100);
        String scope = rawScope == null ? "all" : rawScope.trim();
        if (!"public".equals(scope) && !"room".equals(scope) && !"dm".equals(scope)) {
            scope = "all";
        }
        boolean includePublic = "all".equals(scope) || "public".equals(scope);
        Map<String, SearchHit.Channel> allowed = new LinkedHashMap<>();
        if ("all".equals(scope) || "room".equals(scope)) {
            for (Room room : roomDao.listUserRooms(viewerAccount)) {
                if (room.isCustomRoom()) {
                    allowed.put(room.roomNo, new SearchHit.Channel(room.roomNo, "room", room.name));
                }
            }
        }
        if ("all".equals(scope) || "dm".equals(scope)) {
            for (DmConversation dm : dmDao.listAllUserDms(viewerAccount)) {
                allowed.put(dm.dmNo, new SearchHit.Channel(dm.dmNo, "dm", dm.peerName));
            }
        }
        return messageDao.search(viewerAccount, query, includePublic, allowed, beforeId, 30);
    }

    public synchronized List<Customer> getOnlineUsers() {
        return Collections.unmodifiableList(new ArrayList<Customer>(onlineByAccount.values()));
    }

    public synchronized Set<String> getOnlineAccounts() {
        return new HashSet<>(onlineByAccount.keySet());
    }

    public synchronized boolean isAccountOnline(String account) {
        return onlineByAccount.containsKey(account);
    }

    public synchronized DmConversation openDm(String sessionId, String targetAccount) throws SQLException {
        Customer viewer = member(sessionId);
        return dmDao.openOrCreate(viewer.getAccount(), targetAccount);
    }

    public List<DmConversation> listUserDms(String account, String activeRoomNo) throws SQLException {
        return dmDao.listUserDms(account, normalizeRoomNo(activeRoomNo));
    }

    public synchronized Map<String, Integer> unreadCountsForRooms(String account, List<Room> userRooms,
                                                                  String rawActiveRoomNo) throws SQLException {
        String activeRoom = normalizeRoomNo(rawActiveRoomNo);
        Map<String, Integer> readIds = roomDao.listReadIds(account);
        Map<String, Integer> result = new HashMap<>();
        checkRoomUnread(Room.PUBLIC_NO, account, activeRoom, readIds, result);
        if (userRooms != null) {
            for (Room room : userRooms) {
                if (room.isCustomRoom()) {
                    checkRoomUnread(room.roomNo, account, activeRoom, readIds, result);
                }
            }
        }
        return result;
    }

    private void checkRoomUnread(String roomNo, String account, String activeRoom,
                                 Map<String, Integer> readIds, Map<String, Integer> result) throws SQLException {
        if (roomNo.equals(activeRoom)) return;
        int latestReal = state(roomNo).lastMessageId;
        Integer readId = readIds.get(roomNo);
        if (readId == null) {
            roomDao.initReadIfAbsent(roomNo, account, latestReal);
            return;
        }
        if (latestReal > readId) {
            int count = roomDao.countUnread(roomNo, readId, account);
            if (count > 0) result.put(roomNo, count);
        }
    }

    public synchronized List<Customer> getRoomMembers(String rawRoomNo) throws SQLException {
        String roomNo = normalizeRoomNo(rawRoomNo);
        if (Room.PUBLIC_NO.equals(roomNo)) return getOnlineUsers();
        if (Room.isDmNo(roomNo)) return Collections.unmodifiableList(dmDao.listParticipants(roomNo));
        Room room = roomDao.findRoom(roomNo);
        List<Customer> members = roomDao.listRoomMembers(roomNo);
        if (room != null && !room.isPublic()) {
            List<Customer> ordered = new ArrayList<>(members.size());
            for (Customer m : members) {
                if (room.isOwner(m.getAccount())) ordered.add(m);
            }
            for (Customer m : members) {
                if (!room.isOwner(m.getAccount())) ordered.add(m);
            }
            return Collections.unmodifiableList(ordered);
        }
        return Collections.unmodifiableList(members);
    }

    public synchronized List<Customer> getOnlineRoomMembers(String rawRoomNo) throws SQLException {
        List<Customer> result = new ArrayList<>();
        for (Customer m : getRoomMembers(rawRoomNo)) {
            if (isAccountOnline(m.getAccount())) result.add(m);
        }
        return Collections.unmodifiableList(result);
    }

    public synchronized List<Customer> getOfflineRoomMembers(String rawRoomNo) throws SQLException {
        List<Customer> result = new ArrayList<>();
        for (Customer m : getRoomMembers(rawRoomNo)) {
            if (!isAccountOnline(m.getAccount())) result.add(m);
        }
        return Collections.unmodifiableList(result);
    }

    public synchronized Room createRoom(String sessionId, String requestedNo, String name, String description) throws SQLException {
        Customer owner = member(sessionId);
        Room created = roomDao.createRoom(requestedNo, name, description, owner);
        addSystem(created.roomNo, owner.getName() + " 创建了房间");
        return created;
    }

    public synchronized Room updateRoom(String sessionId, String rawRoomNo, String name,
                                        String description, String announcement) throws SQLException {
        Customer owner = member(sessionId);
        Room before = requireOwner(rawRoomNo, owner.getAccount());
        Room updated = roomDao.updateRoom(before.roomNo, owner.getAccount(), name, description, announcement);
        boolean nameChanged = !before.name.equals(updated.name);
        boolean descChanged = !before.description.equals(updated.description);
        boolean annChanged = !before.announcement.equals(updated.announcement);
        if (nameChanged && !descChanged && !annChanged) {
            addSystem(before.roomNo, "房主将房间名称修改为「" + updated.name + "」");
        } else if (annChanged && !nameChanged && !descChanged) {
            addSystem(before.roomNo, updated.announcement.isEmpty() ? "房主清空了房间公告" : "房主更新了房间公告");
        } else if (nameChanged || descChanged || annChanged) {
            addSystem(before.roomNo, "房主更新了房间信息");
        }
        return updated;
    }

    public synchronized RoomDao.ApplyResult applyToJoin(String sessionId, String roomNo) throws SQLException {
        Customer applicant = member(sessionId);
        String trimmed = roomNo == null ? "" : roomNo.trim();
        if (trimmed.isEmpty() || Room.isDmNo(trimmed)) {
            return new RoomDao.ApplyResult(RoomDao.ApplyResult.Outcome.NOT_FOUND, null);
        }
        if (Room.PUBLIC_NO.equalsIgnoreCase(trimmed)) {
            return new RoomDao.ApplyResult(RoomDao.ApplyResult.Outcome.ALREADY_MEMBER, Room.publicRoom());
        }
        return roomDao.applyToJoin(trimmed, applicant);
    }

    public synchronized boolean cancelOrDismissRequest(String sessionId, String roomNo) throws SQLException {
        Customer customer = member(sessionId);
        return roomDao.cancelOrDismissRequest(normalizeRoomNo(roomNo), customer.getAccount());
    }

    public synchronized Customer approveRequest(String sessionId, String rawRoomNo, String targetAccount) throws SQLException {
        Customer owner = member(sessionId);
        Room room = requireOwner(rawRoomNo, owner.getAccount());
        Customer approved = roomDao.approveRequest(room.roomNo, owner.getAccount(), targetAccount);
        if (approved != null) {
            addSystem(room.roomNo, approved.getName() + " 加入了房间");
        }
        return approved;
    }

    public synchronized boolean rejectRequest(String sessionId, String rawRoomNo, String targetAccount) throws SQLException {
        Customer owner = member(sessionId);
        Room room = requireOwner(rawRoomNo, owner.getAccount());
        return roomDao.rejectRequest(room.roomNo, owner.getAccount(), targetAccount);
    }

    public synchronized Customer kickMember(String sessionId, String rawRoomNo, String targetAccount) throws SQLException {
        Customer owner = member(sessionId);
        Room room = requireOwner(rawRoomNo, owner.getAccount());
        Customer kicked = roomDao.kickMember(room.roomNo, owner.getAccount(), targetAccount);
        if (kicked != null) {
            addSystem(room.roomNo, kicked.getName() + " 已被房主移出房间");
        }
        return kicked;
    }

    public synchronized boolean leaveRoom(String sessionId, String rawRoomNo) throws SQLException {
        Customer user = member(sessionId);
        String roomNo = normalizeRoomNo(rawRoomNo);
        requireAccess(roomNo, user.getAccount());
        if (Room.PUBLIC_NO.equals(roomNo)) {
            throw new IllegalArgumentException("公共聊天室不能退出。");
        }
        if (Room.isDmNo(roomNo)) {
            throw new IllegalArgumentException("私聊会话不支持退出房间操作。");
        }
        boolean removed = roomDao.leaveRoom(roomNo, user.getAccount());
        if (removed) {
            addSystem(roomNo, user.getName() + " 退出了房间");
        }
        return removed;
    }

    public synchronized Room dissolveRoom(String sessionId, String rawRoomNo, AttachmentStore store) throws SQLException {
        Customer owner = member(sessionId);
        Room room = requireOwner(rawRoomNo, owner.getAccount());
        List<Attachment> attachments = roomDao.dissolveRoom(room.roomNo, owner.getAccount());
        roomStates.remove(room.roomNo);
        if (store != null) {
            for (Attachment file : attachments) store.deleteQuietly(file);
        }
        return room;
    }

    public List<Room> listUserRooms(String account) throws SQLException {
        return roomDao.listUserRooms(account);
    }

    public Map<String, Integer> pendingRequestCountsForOwner(String account) throws SQLException {
        return roomDao.pendingRequestCountsForOwner(account);
    }

    public synchronized List<RoomRequest> listPendingRequestsForRoom(String rawRoomNo, String viewerAccount) throws SQLException {
        String roomNo = normalizeRoomNo(rawRoomNo);
        if (Room.PUBLIC_NO.equals(roomNo) || Room.isDmNo(roomNo)) return Collections.emptyList();
        Room room = roomDao.findRoom(roomNo);
        if (room == null || !room.isActive() || !room.isOwner(viewerAccount)) return Collections.emptyList();
        return roomDao.listPendingRequestsForRoom(roomNo);
    }

    public List<RoomRequest> listUserApplications(String account) throws SQLException {
        return roomDao.listUserApplications(account);
    }

    private void addSystemSafe(String roomNo, String text) {
        try {
            addSystem(roomNo, text);
        } catch (SQLException ignored) {
            // 不阻断会话状态更新。
        }
    }

    private void addSystem(String roomNo, String text) throws SQLException {
        RoomState s = state(roomNo);
        expireNotices(s);
        int id = ++globalLastId;
        s.lastId = id;
        s.notices.add(new ChatMessage(id, null, text, Instant.now()));
    }

    private void expireNotices(RoomState s) {
        Instant cutoff = Instant.now().minusSeconds(60);
        s.notices.removeIf(notice -> notice.getSentAt().isBefore(cutoff));
    }
}
