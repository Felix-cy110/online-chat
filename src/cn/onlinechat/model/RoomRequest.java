package cn.onlinechat.model;

import java.time.Instant;

public final class RoomRequest {
    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_REJECTED = "REJECTED";
    public static final String STATUS_KICKED = "KICKED";

    public final String roomNo;
    public final String roomName;
    public final String account;
    public final String name;
    public final String status;
    public final Instant requestedAt;

    public RoomRequest(String roomNo, String roomName, String account, String name, String status, Instant requestedAt) {
        this.roomNo = roomNo;
        this.roomName = roomName == null ? roomNo : roomName;
        this.account = account;
        this.name = name == null ? account : name;
        this.status = status;
        this.requestedAt = requestedAt;
    }
}
