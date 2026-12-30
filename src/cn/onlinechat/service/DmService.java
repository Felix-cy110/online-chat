package cn.onlinechat.service;

import cn.onlinechat.model.DmConversation;

import java.sql.SQLException;
import java.util.List;

/** 管理一对一私聊，按查看者的身份提供对方信息和未读数。 */
public interface DmService {
    /**
     * 打开与指定用户的私聊。双方从任意一侧发起都会复用已有会话。
     *
     * @param sessionId 发起人的在线会话标识
     * @param targetAccount 对方的注册账号
     * @return 已有或新建的私聊会话，消息预览和未读数由 {@link #listUserDms} 提供
     * @throws IllegalStateException 发起人已离线
     * @throws IllegalArgumentException 目标账号为空、不存在或与发起人相同
     * @throws SQLException 查询或创建私聊失败
     */
    DmConversation openDm(String sessionId, String targetAccount) throws SQLException;

    /**
     * 列出用户参与的私聊。尚未发送消息的会话仅在当前打开时出现，
     * 发送首条消息后双方都能在列表中看到它。
     *
     * @param account 查看者账号
     * @param activeRoomNo 当前打开的房间号，对应私聊的未读数显示为零
     * @return 按最近消息时间倒序排列的会话列表
     * @throws SQLException 加载私聊列表或统计未读数失败
     */
    List<DmConversation> listUserDms(String account, String activeRoomNo) throws SQLException;
}
