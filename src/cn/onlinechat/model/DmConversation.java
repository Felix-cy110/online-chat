package cn.onlinechat.model;

import cn.onlinechat.utils.TextUtils;

import java.time.Instant;

/**
 * 从当前查看者角度描述私聊。userA、userB 按账号固定排序，
 * peerAccount 和 peerName 随查看者变化，始终指向对方。
 */
public final class DmConversation {
    private final String dmNo;
    private final String userA;
    private final String userB;
    private final String peerAccount;
    private final String peerName;
    private final Instant createdAt;
    private final int lastMsgId;
    private final Instant lastMsgAt;
    private final String lastMsgBody;
    private final int unreadCount;

    public DmConversation(String dmNo, String userA, String userB, String peerAccount, String peerName,
                          Instant createdAt, int lastMsgId, Instant lastMsgAt, String lastMsgBody, int unreadCount) {
        this.dmNo = dmNo;
        this.userA = userA;
        this.userB = userB;
        this.peerAccount = peerAccount;
        this.peerName = peerName == null || peerName.isEmpty() ? peerAccount : peerName;
        this.createdAt = createdAt;
        this.lastMsgId = lastMsgId;
        this.lastMsgAt = lastMsgAt;
        this.lastMsgBody = TextUtils.orEmpty(lastMsgBody);
        this.unreadCount = unreadCount;
    }

    public String getDmNo() { return dmNo; }
    public String getUserA() { return userA; }
    public String getUserB() { return userB; }
    public String getPeerAccount() { return peerAccount; }
    public String getPeerName() { return peerName; }
    public Instant getCreatedAt() { return createdAt; }
    public int getLastMsgId() { return lastMsgId; }
    public Instant getLastMsgAt() { return lastMsgAt; }
    public String getLastMsgBody() { return lastMsgBody; }
    public int getUnreadCount() { return unreadCount; }

    public boolean involves(String account) {
        return account != null && (userA.equals(account) || userB.equals(account));
    }
}
