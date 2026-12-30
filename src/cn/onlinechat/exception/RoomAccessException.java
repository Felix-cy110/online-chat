package cn.onlinechat.exception;

import cn.onlinechat.model.AccessResult;

public final class RoomAccessException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final AccessResult access;

    public RoomAccessException(AccessResult access) {
        super(access.getMessage());
        this.access = access;
    }

    public AccessResult getAccess() { return access; }
}
