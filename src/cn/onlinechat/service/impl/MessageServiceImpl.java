package cn.onlinechat.service.impl;

import cn.onlinechat.dao.DmDao;
import cn.onlinechat.dao.MessageDao;
import cn.onlinechat.dao.RoomDao;
import cn.onlinechat.model.Attachment;
import cn.onlinechat.model.ChatMessage;
import cn.onlinechat.model.Customer;
import cn.onlinechat.model.MessagePage;
import cn.onlinechat.model.RecallResult;
import cn.onlinechat.model.Room;
import cn.onlinechat.model.RoomAttachment;
import cn.onlinechat.service.AttachmentService;
import cn.onlinechat.service.MessageService;
import cn.onlinechat.service.PresenceService;
import cn.onlinechat.service.RoomService;

import java.io.IOException;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class MessageServiceImpl implements MessageService {
    private final ChatState state;
    private final PresenceService presence;
    private final RoomService rooms;
    private final MessageDao messageDao;
    private final RoomDao roomDao;
    private final DmDao dmDao;
    private final AttachmentService attachments;
    private final MessagePager pager;

    public MessageServiceImpl(ChatState state, PresenceService presence, RoomService rooms,
                              MessageDao messageDao, RoomDao roomDao, DmDao dmDao,
                              AttachmentService attachments) {
        this.state = state;
        this.presence = presence;
        this.rooms = rooms;
        this.messageDao = messageDao;
        this.roomDao = roomDao;
        this.dmDao = dmDao;
        this.attachments = attachments;
        this.pager = new MessagePager(messageDao);
    }

    @Override
    public void post(String sessionId, String rawRoomNo, String text, ChatMessage.Quote quote) throws SQLException {
        saveMessage(sessionId, rawRoomNo, text, quote, null);
    }

    @Override
    public void postAttachment(String sessionId, AttachmentService.Upload upload, String caption,
                               ChatMessage.Quote quote) throws IOException, SQLException {
        upload.complete(file -> {
            String body = file.label() + (caption.isEmpty() ? "" : "\n" + caption);
            saveMessage(sessionId, upload.getRoomNo(), body, quote, file);
        });
    }

    private void saveMessage(String sessionId, String rawRoomNo, String text,
                             ChatMessage.Quote quote, Attachment attachment) throws SQLException {
        synchronized (state) {
            String roomNo = Room.normalizeRoomNo(rawRoomNo);
            Customer sender = presence.member(sessionId);
            rooms.requireAccess(roomNo, sender.getAccount());
            // 全局递增消息编号；只有 Access 写入成功才推进游标。
            int nextId = state.nextMessageId();
            Instant now = Instant.now();
            messageDao.insert(roomNo, new ChatMessage(nextId, sender, text, now, quote, attachment));
            state.messageSaved(roomNo, nextId);
            if (Room.isDmNo(roomNo)) {
                dmDao.recordMessage(roomNo, sender.getAccount(), nextId, now);
            } else {
                roomDao.markRead(roomNo, sender.getAccount(), nextId);
            }
        }
    }

    @Override
    public Attachment attachment(int id, String account) throws SQLException {
        synchronized (state) {
            RoomAttachment found = messageDao.attachmentWithRoom(id);
            if (found == null) return null;
            rooms.requireAccess(found.getRoomNo(), account);
            return found.getAttachment();
        }
    }

    @Override
    public ChatMessage.Quote quote(String rawRoomNo, String account, int id) throws SQLException {
        synchronized (state) {
            String roomNo = Room.normalizeRoomNo(rawRoomNo);
            rooms.requireAccess(roomNo, account);
            return messageDao.quote(roomNo, account, id);
        }
    }

    @Override
    public void recallMessage(String sessionId, String rawRoomNo, int id) throws SQLException {
        synchronized (state) {
            String roomNo = Room.normalizeRoomNo(rawRoomNo);
            Customer actor = presence.member(sessionId);
            rooms.requireAccess(roomNo, actor.getAccount());
            RecallResult result = messageDao.recall(roomNo, id, actor.getAccount());
            if (result.isChanged()) {
                state.bumpLikeVersion(roomNo);
                if (result.getRemovedAttachment() != null) {
                    attachments.deleteQuietly(result.getRemovedAttachment());
                }
            }
        }
    }

    @Override
    public void deleteMessageForViewer(String sessionId, String rawRoomNo, int id) throws SQLException {
        synchronized (state) {
            String roomNo = Room.normalizeRoomNo(rawRoomNo);
            Customer viewer = presence.member(sessionId);
            rooms.requireAccess(roomNo, viewer.getAccount());
            messageDao.deleteForUser(roomNo, id, viewer.getAccount());
        }
    }

    @Override
    public Map<Integer, Customer> recalls(String rawRoomNo, int first, int last) throws SQLException {
        synchronized (state) {
            return messageDao.recalls(Room.normalizeRoomNo(rawRoomNo), first, last);
        }
    }

    @Override
    public void setLike(String sessionId, String rawRoomNo, int id, boolean liked) throws SQLException {
        synchronized (state) {
            String roomNo = Room.normalizeRoomNo(rawRoomNo);
            Customer viewer = presence.member(sessionId);
            rooms.requireAccess(roomNo, viewer.getAccount());
            if (messageDao.setLike(roomNo, id, viewer, liked)) state.bumpLikeVersion(roomNo);
        }
    }

    @Override
    public long getLikeVersion(String rawRoomNo) throws SQLException {
        synchronized (state) {
            return state.likeVersion(Room.normalizeRoomNo(rawRoomNo));
        }
    }

    @Override
    public Map<Integer, List<Customer>> likes(String rawRoomNo, int first, int last) throws SQLException {
        synchronized (state) {
            return messageDao.likes(Room.normalizeRoomNo(rawRoomNo), first, last);
        }
    }

    @Override
    public MessagePage read(String rawRoomNo, String account, String before, String after) throws SQLException {
        synchronized (state) {
            String roomNo = Room.normalizeRoomNo(rawRoomNo);
            rooms.requireAccess(roomNo, account);
            MessagePage page = pager.read(roomNo, account, before, after, state.latestId(roomNo), state.notices(roomNo));
            if (before == null) {
                int readUpTo = page.hasNewer() && !page.getMessages().isEmpty()
                        ? page.getMessages().get(page.getMessages().size() - 1).getId()
                        : state.lastMessageId(roomNo);
                markRead(roomNo, account, readUpTo);
            }
            return page;
        }
    }

    @Override
    public MessagePage readAround(String rawRoomNo, String account, int targetId) throws SQLException {
        synchronized (state) {
            String roomNo = Room.normalizeRoomNo(rawRoomNo);
            rooms.requireAccess(roomNo, account);
            MessagePage page = pager.readAround(roomNo, account, targetId, state.latestId(roomNo));
            int lastMessageId = state.lastMessageId(roomNo);
            if (!page.hasNewer() && lastMessageId > 0) markRead(roomNo, account, lastMessageId);
            return page;
        }
    }

    private void markRead(String roomNo, String account, int readUpTo) throws SQLException {
        if (Room.isDmNo(roomNo)) {
            if (readUpTo > 0) dmDao.markRead(roomNo, account, readUpTo);
        } else {
            roomDao.markRead(roomNo, account, Math.max(0, readUpTo));
        }
    }
}
