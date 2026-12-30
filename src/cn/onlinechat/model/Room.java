package cn.onlinechat.model;

import cn.onlinechat.enums.RoomStatus;
import cn.onlinechat.utils.TextUtils;

import java.time.Instant;

public final class Room {
    public static final String PUBLIC_NO = "public";
    public static final String DM_PREFIX = "dm_";

    private final String roomNo;
    private final String name;
    private final String ownerAccount;
    private final String ownerName;
    private final Instant createdAt;
    private final RoomStatus status;
    private final String description;
    private final String announcement;
    private final String peerAccount;

    public Room(String roomNo, String name, String ownerAccount, String ownerName, Instant createdAt, RoomStatus status) {
        this(roomNo, name, ownerAccount, ownerName, createdAt, status, "", "", "");
    }

    public Room(String roomNo, String name, String ownerAccount, String ownerName, Instant createdAt, RoomStatus status,
                String description, String announcement) {
        this(roomNo, name, ownerAccount, ownerName, createdAt, status, description, announcement, "");
    }

    public Room(String roomNo, String name, String ownerAccount, String ownerName, Instant createdAt, RoomStatus status,
                String description, String announcement, String peerAccount) {
        this.roomNo = roomNo;
        this.name = name;
        this.ownerAccount = TextUtils.orEmpty(ownerAccount);
        this.ownerName = TextUtils.orEmpty(ownerName);
        this.createdAt = createdAt;
        this.status = status;
        this.description = TextUtils.orEmpty(description);
        this.announcement = TextUtils.orEmpty(announcement);
        this.peerAccount = TextUtils.orEmpty(peerAccount);
    }

    public String getRoomNo() { return roomNo; }
    public String getName() { return name; }
    public String getOwnerAccount() { return ownerAccount; }
    public String getOwnerName() { return ownerName; }
    public Instant getCreatedAt() { return createdAt; }
    public RoomStatus getStatus() { return status; }
    public String getDescription() { return description; }
    public String getAnnouncement() { return announcement; }
    public String getPeerAccount() { return peerAccount; }

    public static String normalizeRoomNo(String roomNo) {
        String trimmed = TextUtils.trimToEmpty(roomNo);
        return trimmed.isEmpty() ? PUBLIC_NO : trimmed;
    }

    public static boolean isDmNo(String roomNo) {
        return roomNo != null && roomNo.startsWith(DM_PREFIX);
    }

    public boolean isPublic() {
        return PUBLIC_NO.equals(roomNo);
    }

    public boolean isDm() {
        return isDmNo(roomNo);
    }

    public boolean isCustomRoom() {
        return !isPublic() && !isDm();
    }

    public boolean isActive() {
        return status == RoomStatus.ACTIVE;
    }

    public boolean isOwner(String account) {
        return !isPublic() && !isDm() && ownerAccount != null && !ownerAccount.isEmpty() && ownerAccount.equals(account);
    }

    public static Room publicRoom() {
        return new Room(PUBLIC_NO, "公共聊天室", "", "", Instant.EPOCH, RoomStatus.ACTIVE);
    }

    public static Room dmRoom(String dmNo, Customer peer, Instant createdAt) {
        return new Room(dmNo, peer.getName(), "", "", createdAt, RoomStatus.ACTIVE, "", "", peer.getAccount());
    }
}
