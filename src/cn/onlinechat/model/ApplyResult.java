package cn.onlinechat.model;

import cn.onlinechat.enums.ApplyOutcome;

/** 加入申请及其目标房间。结果为 {@link ApplyOutcome#NOT_FOUND} 时房间为空。 */
public final class ApplyResult {
    private final ApplyOutcome outcome;
    private final Room room;

    public ApplyResult(ApplyOutcome outcome, Room room) {
        this.outcome = outcome;
        this.room = room;
    }

    public ApplyOutcome getOutcome() { return outcome; }
    public Room getRoom() { return room; }
}
