package cn.onlinechat.model;

import java.time.Instant;
import java.util.List;

public final class SearchHit {
    public final int msgId;
    public final String roomNo;
    public final String channelType;
    public final String channelName;
    public final Customer sender;
    public final String body;
    public final String attachmentName;
    public final Instant sentAt;

    public SearchHit(int msgId, String roomNo, String channelType, String channelName,
                     Customer sender, String body, String attachmentName, Instant sentAt) {
        this.msgId = msgId;
        this.roomNo = roomNo;
        this.channelType = channelType;
        this.channelName = channelName == null ? roomNo : channelName;
        this.sender = sender;
        this.body = body == null ? "" : body;
        this.attachmentName = attachmentName == null ? "" : attachmentName;
        this.sentAt = sentAt;
    }

    public static final class Channel {
        public final String roomNo;
        public final String type;
        public final String name;

        public Channel(String roomNo, String type, String name) {
            this.roomNo = roomNo;
            this.type = type;
            this.name = name == null ? roomNo : name;
        }
    }

    public static final class SearchPage {
        public final List<SearchHit> hits;
        public final boolean hasMore;

        public SearchPage(List<SearchHit> hits, boolean hasMore) {
            this.hits = hits;
            this.hasMore = hasMore;
        }
    }
}
