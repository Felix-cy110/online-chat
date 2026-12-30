package cn.onlinechat.enums;

/** 同一账号在一个房间中的申请状态。被移出后保留 KICKED，重新申请时可回到 PENDING。 */
public enum RoomRequestStatus {
    PENDING, APPROVED, REJECTED, KICKED, UNKNOWN;

    // 旧库中的未知状态不能当成有效状态，空值仍表示无记录。
    public static RoomRequestStatus fromDatabase(String value) {
        if (value == null) return null;
        for (RoomRequestStatus status : values()) {
            if (status.name().equals(value)) return status;
        }
        return UNKNOWN;
    }
}
