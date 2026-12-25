package cn.onlinechat.model;

import java.time.Instant;

public final class DmConversation {
    public final String dmNo;
    public final String userA;
    public final String userB;
    public final String peerAccount;
    public final String peerName;
    public final Instant createdAt;
    public final int lastMsgId;
    public final Instant lastMsgAt;
    public final String lastMsgBody;
    public final int unreadCount;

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
        this.lastMsgBody = lastMsgBody == null ? "" : lastMsgBody;
        this.unreadCount = unreadCount;
    }

    public boolean involves(String account) {
        return account != null && (userA.equals(account) || userB.equals(account));
    }
}
