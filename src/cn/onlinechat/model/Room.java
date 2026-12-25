package cn.onlinechat.model;

import java.time.Instant;

public final class Room {
    public static final String PUBLIC_NO = "public";
    public static final String DM_PREFIX = "dm_";
    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_CLOSED = "CLOSED";

    public final String roomNo;
    public final String name;
    public final String ownerAccount;
    public final String ownerName;
    public final Instant createdAt;
    public final String status;
    public final String description;
    public final String announcement;
    public final String peerAccount;

    public Room(String roomNo, String name, String ownerAccount, String ownerName, Instant createdAt, String status) {
        this(roomNo, name, ownerAccount, ownerName, createdAt, status, "", "", "");
    }

    public Room(String roomNo, String name, String ownerAccount, String ownerName, Instant createdAt, String status,
                String description, String announcement) {
        this(roomNo, name, ownerAccount, ownerName, createdAt, status, description, announcement, "");
    }

    public Room(String roomNo, String name, String ownerAccount, String ownerName, Instant createdAt, String status,
                String description, String announcement, String peerAccount) {
        this.roomNo = roomNo;
        this.name = name;
        this.ownerAccount = ownerAccount == null ? "" : ownerAccount;
        this.ownerName = ownerName == null ? "" : ownerName;
        this.createdAt = createdAt;
        this.status = status;
        this.description = description == null ? "" : description;
        this.announcement = announcement == null ? "" : announcement;
        this.peerAccount = peerAccount == null ? "" : peerAccount;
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
        return STATUS_ACTIVE.equals(status);
    }

    public boolean isOwner(String account) {
        return !isPublic() && !isDm() && ownerAccount != null && !ownerAccount.isEmpty() && ownerAccount.equals(account);
    }

    public static Room publicRoom() {
        return new Room(PUBLIC_NO, "公共聊天室", "", "", Instant.EPOCH, STATUS_ACTIVE);
    }

    public static Room dmRoom(String dmNo, Customer peer, Instant createdAt) {
        return new Room(dmNo, peer.getName(), "", "", createdAt, STATUS_ACTIVE, "", "", peer.getAccount());
    }
}
