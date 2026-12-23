package cn.onlinechat.model;

import java.time.Instant;

public class ChatMessage {
    private final int id;
    private final Customer sender;
    private final String text;
    private final Instant sentAt;
    private final Quote quote;
    private final Attachment attachment;

    public ChatMessage(int id, Customer sender, String text, Instant sentAt) {
        this(id, sender, text, sentAt, null, null);
    }

    public ChatMessage(int id, Customer sender, String text, Instant sentAt, Quote quote, Attachment attachment) {
        this.id = id;
        this.sender = sender;
        this.text = text;
        this.sentAt = sentAt;
        this.quote = quote;
        this.attachment = attachment;
    }

    public int getId() { return id; }
    public Customer getSender() { return sender; }
    public String getText() { return text; }
    public Instant getSentAt() { return sentAt; }
    public boolean isSystem() { return sender == null; }
    public Quote getQuote() { return quote; }
    public Attachment getAttachment() { return attachment; }

    public static final class Quote {
        public final int id;
        public final String name;
        public final String text;

        public Quote(int id, String name, String text) {
            this.id = id;
            this.name = name;
            this.text = text;
        }
    }
}
