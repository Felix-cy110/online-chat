package cn.onlinechat.enums;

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
