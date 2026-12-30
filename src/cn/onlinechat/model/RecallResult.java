package cn.onlinechat.model;

public final class RecallResult {
    private final boolean changed;
    private final Attachment removedAttachment;

    public RecallResult(boolean changed, Attachment removedAttachment) {
        this.changed = changed;
        this.removedAttachment = removedAttachment;
    }

    public boolean isChanged() { return changed; }
    public Attachment getRemovedAttachment() { return removedAttachment; }
}
