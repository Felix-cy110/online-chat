package cn.onlinechat.model;

import java.time.Instant;

/** 聊天时间线中的一条记录。临时系统提示与普通消息共用编号序列，以发送者为空来区分。 */
public final class ChatMessage {
    private final int id;
    private final Customer sender;
    private final String text;
    private final Instant sentAt;
    private final Quote quote;
    private final Attachment attachment;
    private final boolean recalled;

    public ChatMessage(int id, Customer sender, String text, Instant sentAt) {
        this(id, sender, text, sentAt, null, null, false);
    }

    public ChatMessage(int id, Customer sender, String text, Instant sentAt, Quote quote, Attachment attachment) {
        this(id, sender, text, sentAt, quote, attachment, false);
    }

    public ChatMessage(int id, Customer sender, String text, Instant sentAt, Quote quote, Attachment attachment, boolean recalled) {
        this.id = id;
        this.sender = sender;
        this.text = text;
        this.sentAt = sentAt;
        this.quote = quote;
        this.attachment = attachment;
        this.recalled = recalled;
    }

    public int getId() { return id; }
    public Customer getSender() { return sender; }
    public String getText() { return text; }
    public Instant getSentAt() { return sentAt; }
    public boolean isSystem() { return sender == null; }
    public Quote getQuote() { return quote; }
    public Attachment getAttachment() { return attachment; }
    public boolean isRecalled() { return recalled; }

    /** 回复中引用的原消息。这里的撤回标记属于原消息，回复本身有独立的撤回状态。 */
    public static final class Quote {
        private final int id;
        private final String name;
        private final String text;
        private final boolean recalled;

        public Quote(int id, String name, String text) {
            this(id, name, text, false);
        }

        public Quote(int id, String name, String text, boolean recalled) {
            this.id = id;
            this.name = name;
            this.text = text;
            this.recalled = recalled;
        }

        public int getId() { return id; }
        public String getName() { return name; }
        public String getText() { return text; }
        public boolean isRecalled() { return recalled; }
    }
}
