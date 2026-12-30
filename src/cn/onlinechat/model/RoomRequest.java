package cn.onlinechat.model;

import cn.onlinechat.enums.RoomRequestStatus;

import java.time.Instant;

/** 房主审批列表和个人申请列表共用的记录，账号和姓名都指申请人。 */
public final class RoomRequest {
    private final String roomNo;
    private final String roomName;
    private final String account;
    private final String name;
    private final RoomRequestStatus status;
    private final Instant requestedAt;

    public RoomRequest(String roomNo, String roomName, String account, String name, RoomRequestStatus status, Instant requestedAt) {
        this.roomNo = roomNo;
        this.roomName = roomName == null ? roomNo : roomName;
        this.account = account;
        this.name = name == null ? account : name;
        this.status = status;
        this.requestedAt = requestedAt;
    }

    public String getRoomNo() { return roomNo; }
    public String getRoomName() { return roomName; }
    public String getAccount() { return account; }
    public String getName() { return name; }
    public RoomRequestStatus getStatus() { return status; }
    public Instant getRequestedAt() { return requestedAt; }
}
