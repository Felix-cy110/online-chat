package cn.onlinechat.model;

import cn.onlinechat.enums.ApplyOutcome;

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
