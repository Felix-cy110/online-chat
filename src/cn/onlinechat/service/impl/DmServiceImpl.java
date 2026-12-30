package cn.onlinechat.service.impl;

import cn.onlinechat.dao.DmDao;
import cn.onlinechat.model.Customer;
import cn.onlinechat.model.DmConversation;
import cn.onlinechat.model.Room;
import cn.onlinechat.service.DmService;
import cn.onlinechat.service.PresenceService;
import cn.onlinechat.utils.TextUtils;

import java.sql.SQLException;
import java.util.List;

public final class DmServiceImpl implements DmService {
    private final ChatState state;
    private final PresenceService presence;
    private final DmDao dmDao;

    public DmServiceImpl(ChatState state, PresenceService presence, DmDao dmDao) {
        this.state = state;
        this.presence = presence;
        this.dmDao = dmDao;
    }

    @Override
    public DmConversation openDm(String sessionId, String targetAccount) throws SQLException {
        synchronized (state) {
            Customer viewer = presence.member(sessionId);
            String a1 = TextUtils.trimToEmpty(viewer.getAccount());
            String a2 = TextUtils.trimToEmpty(targetAccount);
            if (a1.isEmpty() || a2.isEmpty()) {
                throw new IllegalArgumentException("请选择私聊对象。");
            }
            if (a1.equals(a2)) {
                throw new IllegalArgumentException("不能与自己发起私聊。");
            }
            return dmDao.openOrCreate(a1, a2);
        }
    }

    @Override
    public List<DmConversation> listUserDms(String account, String activeRoomNo) throws SQLException {
        return dmDao.listUserDms(account, Room.normalizeRoomNo(activeRoomNo));
    }
}
