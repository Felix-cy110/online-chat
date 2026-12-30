package cn.onlinechat.model;

import cn.onlinechat.utils.TextUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 一条搜索结果，通过房间号和消息编号定位原消息。 */
public final class SearchHit {
    private final int msgId;
    private final String roomNo;
    private final String channelType;
    private final String channelName;
    private final Customer sender;
    private final String body;
    private final String attachmentName;
    private final Instant sentAt;

    public SearchHit(int msgId, String roomNo, String channelType, String channelName,
                     Customer sender, String body, String attachmentName, Instant sentAt) {
        this.msgId = msgId;
        this.roomNo = roomNo;
        this.channelType = channelType;
        this.channelName = channelName == null ? roomNo : channelName;
        this.sender = sender;
        this.body = TextUtils.orEmpty(body);
        this.attachmentName = TextUtils.orEmpty(attachmentName);
        this.sentAt = sentAt;
    }

    public int getMsgId() { return msgId; }
    public String getRoomNo() { return roomNo; }
    public String getChannelType() { return channelType; }
    public String getChannelName() { return channelName; }
    public Customer getSender() { return sender; }
    public String getBody() { return body; }
    public String getAttachmentName() { return attachmentName; }
    public Instant getSentAt() { return sentAt; }

    /** 搜索前根据查看者权限收集的会话信息，私聊使用对方姓名作为显示名称。 */
    public static final class Channel {
        private final String roomNo;
        private final String type;
        private final String name;

        public Channel(String roomNo, String type, String name) {
            this.roomNo = roomNo;
            this.type = type;
            this.name = name == null ? roomNo : name;
        }

        public String getRoomNo() { return roomNo; }
        public String getType() { return type; }
        public String getName() { return name; }
    }

    /** 按消息编号倒序排列的只读结果页，存在更早的匹配项时 hasMore 为真。 */
    public static final class SearchPage {
        private final List<SearchHit> hits;
        private final boolean hasMore;

        public SearchPage(List<SearchHit> hits, boolean hasMore) {
            this.hits = Collections.unmodifiableList(new ArrayList<>(hits));
            this.hasMore = hasMore;
        }

        public List<SearchHit> getHits() { return hits; }
        public boolean hasMore() { return hasMore; }
    }
}
