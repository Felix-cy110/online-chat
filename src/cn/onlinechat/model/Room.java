package cn.onlinechat.model;

import java.time.Instant;

public final class Room {
    public static final String PUBLIC_NO = "public";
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

    public Room(String roomNo, String name, String ownerAccount, String ownerName, Instant createdAt, String status) {
        this(roomNo, name, ownerAccount, ownerName, createdAt, status, "", "");
    }

    public Room(String roomNo, String name, String ownerAccount, String ownerName, Instant createdAt, String status,
                String description, String announcement) {
        this.roomNo = roomNo;
        this.name = name;
        this.ownerAccount = ownerAccount == null ? "" : ownerAccount;
        this.ownerName = ownerName == null ? "" : ownerName;
        this.createdAt = createdAt;
        this.status = status;
        this.description = description == null ? "" : description;
        this.announcement = announcement == null ? "" : announcement;
    }

    public boolean isPublic() {
        return PUBLIC_NO.equals(roomNo);
    }

    public boolean isActive() {
        return STATUS_ACTIVE.equals(status);
    }

    public boolean isOwner(String account) {
        return !isPublic() && ownerAccount != null && !ownerAccount.isEmpty() && ownerAccount.equals(account);
    }

    public static Room publicRoom() {
        return new Room(PUBLIC_NO, "公共聊天室", "", "", Instant.EPOCH, STATUS_ACTIVE);
    }
}
