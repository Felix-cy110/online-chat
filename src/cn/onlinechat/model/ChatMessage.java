package cn.onlinechat.model;

import java.time.Instant;

public class ChatMessage {
    private final Customer sender;
    private final String text;
    private final Instant sentAt;

    public ChatMessage(Customer sender, String text, Instant sentAt) {
        this.sender = sender;
        this.text = text;
        this.sentAt = sentAt;
    }

    public Customer getSender() { return sender; }
    public String getText() { return text; }
    public Instant getSentAt() { return sentAt; }
    public boolean isSystem() { return sender == null; }
}
