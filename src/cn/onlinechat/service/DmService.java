package cn.onlinechat.service;

import cn.onlinechat.model.DmConversation;

import java.sql.SQLException;
import java.util.List;

public interface DmService {
    DmConversation openDm(String sessionId, String targetAccount) throws SQLException;

    List<DmConversation> listUserDms(String account, String activeRoomNo) throws SQLException;
}
