package cn.onlinechat.service.impl;

import cn.onlinechat.dao.DmDao;
import cn.onlinechat.dao.RoomDao;
import cn.onlinechat.enums.ApplyOutcome;
import cn.onlinechat.enums.RoomRequestStatus;
import cn.onlinechat.exception.RoomAccessException;
import cn.onlinechat.model.AccessResult;
import cn.onlinechat.model.ApplyResult;
import cn.onlinechat.model.Attachment;
import cn.onlinechat.model.Customer;
import cn.onlinechat.model.DmConversation;
import cn.onlinechat.model.Room;
import cn.onlinechat.model.RoomRequest;
import cn.onlinechat.service.AttachmentService;
import cn.onlinechat.service.PresenceService;
import cn.onlinechat.service.RoomService;
import cn.onlinechat.utils.TextUtils;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class RoomServiceImpl implements RoomService {
    private final ChatState state;
    private final PresenceService presence;
    private final RoomDao roomDao;
    private final DmDao dmDao;
    private final AttachmentService attachmentService;

    public RoomServiceImpl(ChatState state, PresenceService presence, RoomDao roomDao, DmDao dmDao,
                           AttachmentService attachmentService) {
        this.state = state;
        this.presence = presence;
        this.roomDao = roomDao;
        this.dmDao = dmDao;
        this.attachmentService = attachmentService;
    }

    @Override
    public AccessResult checkAccess(String rawRoomNo, String account) throws SQLException {
        synchronized (state) {
            String roomNo = Room.normalizeRoomNo(rawRoomNo);
            if (Room.PUBLIC_NO.equals(roomNo)) return AccessResult.allow(Room.publicRoom());
            if (Room.isDmNo(roomNo)) {
                DmConversation dm = dmDao.findByNoForViewer(roomNo, account);
                if (dm == null) {
                    return AccessResult.deny(null, 403, "dm_denied", "您无权访问该私聊会话或会话不存在。");
                }
                return AccessResult.allow(Room.dmRoom(dm.getDmNo(), new Customer(dm.getPeerAccount(), dm.getPeerName()), dm.getCreatedAt()));
            }
            Room room = roomDao.findRoom(roomNo);
            if (room == null) {
                return AccessResult.deny(null, 404, "not_found", "该房间不存在。");
            }
            if (!room.isActive()) {
                return AccessResult.deny(room, 410, "closed", "房间「" + room.getName() + "」已被房主注销。");
            }
            if (roomDao.isMember(roomNo, account)) {
                return AccessResult.allow(room);
            }
            RoomRequestStatus status = roomDao.requestStatus(roomNo, account);
            if (status == RoomRequestStatus.KICKED) {
                return AccessResult.deny(room, 403, "kicked", "您已被房主移出房间「" + room.getName() + "」。");
            }
            if (status == RoomRequestStatus.PENDING) {
                return AccessResult.deny(room, 403, "pending", "您对房间「" + room.getName() + "」的加入申请正在等待房主同意。");
            }
            return AccessResult.deny(room, 403, "denied", "您尚未加入房间「" + room.getName() + "」，请先申请加入。");
        }
    }

    @Override
    public Room requireAccess(String rawRoomNo, String account) throws SQLException {
        synchronized (state) {
            AccessResult result = checkAccess(rawRoomNo, account);
            if (!result.isAllowed()) throw new RoomAccessException(result);
            return result.getRoom();
        }
    }

    private Room requireOwner(String rawRoomNo, String account) throws SQLException {
        synchronized (state) {
            String roomNo = Room.normalizeRoomNo(rawRoomNo);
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
                throw new RoomAccessException(AccessResult.deny(room, 410, "closed", "房间「" + room.getName() + "」已被房主注销。"));
            }
            if (!room.isOwner(account)) {
                throw new RoomAccessException(AccessResult.deny(room, 403, "not_owner", "仅房主可以执行该操作。"));
            }
            return room;
        }
    }

    @Override
    public Map<String, Integer> unreadCountsForRooms(String account, List<Room> userRooms,
            String rawActiveRoomNo) throws SQLException {
        synchronized (state) {
            String activeRoom = Room.normalizeRoomNo(rawActiveRoomNo);
            Map<String, Integer> readIds = roomDao.listReadIds(account);
            Map<String, Integer> result = new HashMap<>();
            checkRoomUnread(Room.PUBLIC_NO, account, activeRoom, readIds, result);
            if (userRooms != null) {
                for (Room room : userRooms) {
                    if (room.isCustomRoom()) {
                        checkRoomUnread(room.getRoomNo(), account, activeRoom, readIds, result);
                    }
                }
            }
            return result;
        }
    }

    private void checkRoomUnread(String roomNo, String account, String activeRoom,
                                 Map<String, Integer> readIds, Map<String, Integer> result) throws SQLException {
        if (roomNo.equals(activeRoom)) return;
        int latestReal = state.lastMessageId(roomNo);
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

    @Override
    public List<Customer> getRoomMembers(String rawRoomNo) throws SQLException {
        synchronized (state) {
            String roomNo = Room.normalizeRoomNo(rawRoomNo);
            if (Room.PUBLIC_NO.equals(roomNo)) return presence.getOnlineUsers();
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
    }

    @Override
    public List<Customer> getOnlineRoomMembers(String rawRoomNo) throws SQLException {
        synchronized (state) {
            List<Customer> result = new ArrayList<>();
            for (Customer m : getRoomMembers(rawRoomNo)) {
                if (presence.isAccountOnline(m.getAccount())) result.add(m);
            }
            return Collections.unmodifiableList(result);
        }
    }

    @Override
    public List<Customer> getOfflineRoomMembers(String rawRoomNo) throws SQLException {
        synchronized (state) {
            List<Customer> result = new ArrayList<>();
            for (Customer m : getRoomMembers(rawRoomNo)) {
                if (!presence.isAccountOnline(m.getAccount())) result.add(m);
            }
            return Collections.unmodifiableList(result);
        }
    }

    @Override
    public Room createRoom(String sessionId, String requestedNo, String name, String description) throws SQLException {
        synchronized (state) {
            Customer owner = presence.member(sessionId);
            String roomName = validateName(name);
            String desc = validateDescription(description);
            String customNo = TextUtils.trimToEmpty(requestedNo);
            if (!customNo.isEmpty()) {
                if (!customNo.matches("[A-Za-z0-9]{4,12}")) {
                    throw new IllegalArgumentException("房间号需为 4 到 12 位字母或数字。");
                }
                if (Room.PUBLIC_NO.equalsIgnoreCase(customNo) || "0".equals(customNo)) {
                    throw new IllegalArgumentException("该房间号为系统保留，请换一个或留空自动生成。");
                }
            }
            Room created = roomDao.createRoom(customNo, roomName, desc, owner);
            state.addSystem(created.getRoomNo(), owner.getName() + " 创建了房间");
            return created;
        }
    }

    @Override
    public Room updateRoom(String sessionId, String rawRoomNo, String name,
            String description, String announcement) throws SQLException {
        synchronized (state) {
            Customer owner = presence.member(sessionId);
            Room before = requireOwner(rawRoomNo, owner.getAccount());
            String roomName = validateName(name);
            String desc = validateDescription(description);
            String ann = TextUtils.normalizeMultiline(announcement);
            if (ann.length() > 500) {
                throw new IllegalArgumentException("房间公告不能超过 500 个字符。");
            }
            Room updated = roomDao.updateRoom(before.getRoomNo(), owner.getAccount(), roomName, desc, ann);
            boolean nameChanged = !before.getName().equals(updated.getName());
            boolean descChanged = !before.getDescription().equals(updated.getDescription());
            boolean annChanged = !before.getAnnouncement().equals(updated.getAnnouncement());
            if (nameChanged && !descChanged && !annChanged) {
                state.addSystem(before.getRoomNo(), "房主将房间名称修改为「" + updated.getName() + "」");
            } else if (annChanged && !nameChanged && !descChanged) {
                state.addSystem(before.getRoomNo(), updated.getAnnouncement().isEmpty() ? "房主清空了房间公告" : "房主更新了房间公告");
            } else if (nameChanged || descChanged || annChanged) {
                state.addSystem(before.getRoomNo(), "房主更新了房间信息");
            }
            return updated;
        }
    }

    @Override
    public ApplyResult applyToJoin(String sessionId, String roomNo) throws SQLException {
        synchronized (state) {
            Customer applicant = presence.member(sessionId);
            String trimmed = TextUtils.trimToEmpty(roomNo);
            if (trimmed.isEmpty() || Room.isDmNo(trimmed)) {
                return new ApplyResult(ApplyOutcome.NOT_FOUND, null);
            }
            if (Room.PUBLIC_NO.equalsIgnoreCase(trimmed)) {
                return new ApplyResult(ApplyOutcome.ALREADY_MEMBER, Room.publicRoom());
            }
            return roomDao.applyToJoin(trimmed, applicant);
        }
    }

    @Override
    public boolean cancelOrDismissRequest(String sessionId, String roomNo) throws SQLException {
        synchronized (state) {
            Customer customer = presence.member(sessionId);
            return roomDao.cancelOrDismissRequest(Room.normalizeRoomNo(roomNo), customer.getAccount());
        }
    }

    @Override
    public Customer approveRequest(String sessionId, String rawRoomNo, String targetAccount) throws SQLException {
        synchronized (state) {
            Customer owner = presence.member(sessionId);
            Room room = requireOwner(rawRoomNo, owner.getAccount());
            Customer approved = roomDao.approveRequest(room.getRoomNo(), owner.getAccount(), targetAccount);
            if (approved != null) {
                state.addSystem(room.getRoomNo(), approved.getName() + " 加入了房间");
            }
            return approved;
        }
    }

    @Override
    public boolean rejectRequest(String sessionId, String rawRoomNo, String targetAccount) throws SQLException {
        synchronized (state) {
            Customer owner = presence.member(sessionId);
            Room room = requireOwner(rawRoomNo, owner.getAccount());
            return roomDao.rejectRequest(room.getRoomNo(), owner.getAccount(), targetAccount);
        }
    }

    @Override
    public Customer kickMember(String sessionId, String rawRoomNo, String targetAccount) throws SQLException {
        synchronized (state) {
            Customer owner = presence.member(sessionId);
            Room room = requireOwner(rawRoomNo, owner.getAccount());
            Customer kicked = roomDao.kickMember(room.getRoomNo(), owner.getAccount(), targetAccount);
            if (kicked != null) {
                state.addSystem(room.getRoomNo(), kicked.getName() + " 已被房主移出房间");
            }
            return kicked;
        }
    }

    @Override
    public boolean leaveRoom(String sessionId, String rawRoomNo) throws SQLException {
        synchronized (state) {
            Customer user = presence.member(sessionId);
            String roomNo = Room.normalizeRoomNo(rawRoomNo);
            requireAccess(roomNo, user.getAccount());
            if (Room.PUBLIC_NO.equals(roomNo)) {
                throw new IllegalArgumentException("公共聊天室不能退出。");
            }
            if (Room.isDmNo(roomNo)) {
                throw new IllegalArgumentException("私聊会话不支持退出房间操作。");
            }
            boolean removed = roomDao.leaveRoom(roomNo, user.getAccount());
            if (removed) {
                state.addSystem(roomNo, user.getName() + " 退出了房间");
            }
            return removed;
        }
    }

    @Override
    public Room dissolveRoom(String sessionId, String rawRoomNo) throws SQLException {
        synchronized (state) {
            Customer owner = presence.member(sessionId);
            Room room = requireOwner(rawRoomNo, owner.getAccount());
            List<Attachment> attachments = roomDao.dissolveRoom(room.getRoomNo(), owner.getAccount());
            state.removeRoom(room.getRoomNo());
            for (Attachment file : attachments) attachmentService.deleteQuietly(file);
            return room;
        }
    }

    @Override
    public List<Room> listUserRooms(String account) throws SQLException {
        return roomDao.listUserRooms(account);
    }

    @Override
    public Map<String, Integer> pendingRequestCountsForOwner(String account) throws SQLException {
        return roomDao.pendingRequestCountsForOwner(account);
    }

    @Override
    public List<RoomRequest> listPendingRequestsForRoom(String rawRoomNo, String viewerAccount) throws SQLException {
        synchronized (state) {
            String roomNo = Room.normalizeRoomNo(rawRoomNo);
            if (Room.PUBLIC_NO.equals(roomNo) || Room.isDmNo(roomNo)) return Collections.emptyList();
            Room room = roomDao.findRoom(roomNo);
            if (room == null || !room.isActive() || !room.isOwner(viewerAccount)) return Collections.emptyList();
            return roomDao.listPendingRequestsForRoom(roomNo);
        }
    }

    @Override
    public List<RoomRequest> listUserApplications(String account) throws SQLException {
        return roomDao.listUserApplications(account);
    }

    private String validateName(String name) {
        String roomName = TextUtils.trimToEmpty(name);
        if (roomName.isEmpty() || roomName.length() > 30) {
            throw new IllegalArgumentException("房间名称不能为空，且不能超过 30 个字符。");
        }
        return roomName;
    }

    private String validateDescription(String description) {
        String desc = TextUtils.normalizeMultiline(description);
        if (desc.length() > 200) {
            throw new IllegalArgumentException("房间简介不能超过 200 个字符。");
        }
        return desc;
    }
}
