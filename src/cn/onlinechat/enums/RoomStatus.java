package cn.onlinechat.enums;

public enum RoomStatus {
    ACTIVE, CLOSED, UNKNOWN;

    // 旧库中的未知状态不能当成有效状态，空值仍表示无记录。
    public static RoomStatus fromDatabase(String value) {
        if (value == null) return null;
        for (RoomStatus status : values()) {
            if (status.name().equals(value)) return status;
        }
        return UNKNOWN;
    }
}
