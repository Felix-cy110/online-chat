package cn.onlinechat.exception;

import cn.onlinechat.model.AccessResult;

/** 携带完整的访问检查结果，供 Web 层根据状态码和拒绝原因决定如何响应。 */
public final class RoomAccessException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final AccessResult access;

    public RoomAccessException(AccessResult access) {
        super(access.getMessage());
        this.access = access;
    }

    public AccessResult getAccess() { return access; }
}
