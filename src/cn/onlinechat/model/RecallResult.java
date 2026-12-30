package cn.onlinechat.model;

/** 撤回事务的结果。首次撤回才需要刷新点赞版本，原有附件信息供事务提交后清理文件。 */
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
