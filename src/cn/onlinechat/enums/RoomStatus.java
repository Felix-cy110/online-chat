package cn.onlinechat.enums;

/** 房间的存储状态。枚举名直接写入数据库，只有 ACTIVE 允许成员进入。 */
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
