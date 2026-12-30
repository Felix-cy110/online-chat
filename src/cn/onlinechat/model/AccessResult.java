package cn.onlinechat.model;

/**
 * 房间访问检查结果。拒绝访问时也可能携带房间信息，例如房间已关闭。
 * 判断是否允许进入应使用 {@link #isAllowed()}。
 */
public final class AccessResult {
    private final boolean allowed;
    private final Room room;
    private final int httpStatus;
    private final String code;
    private final String message;

    private AccessResult(boolean allowed, Room room, int httpStatus, String code, String message) {
        this.allowed = allowed;
        this.room = room;
        this.httpStatus = httpStatus;
        this.code = code;
        this.message = message;
    }

    public boolean isAllowed() { return allowed; }
    public Room getRoom() { return room; }
    public int getHttpStatus() { return httpStatus; }
    public String getCode() { return code; }
    public String getMessage() { return message; }

    public static AccessResult allow(Room room) {
        return new AccessResult(true, room, 200, "ok", "");
    }

    public static AccessResult deny(Room room, int status, String code, String message) {
        return new AccessResult(false, room, status, code, message);
    }
}
