package cn.onlinechat.model;

/** 将附件与数据库中查到的所属房间一起返回，供下载和预览前校验访问权限。 */
public final class RoomAttachment {
    private final Attachment attachment;
    private final String roomNo;

    public RoomAttachment(Attachment attachment, String roomNo) {
        this.attachment = attachment;
        this.roomNo = roomNo;
    }

    public Attachment getAttachment() { return attachment; }
    public String getRoomNo() { return roomNo; }
}
