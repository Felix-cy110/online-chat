package cn.onlinechat.model;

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
