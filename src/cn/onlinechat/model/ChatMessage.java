package cn.onlinechat.model;

import java.time.Instant;

public class ChatMessage {
    private final String sender;
    private final String text;
    private final Instant sentAt;
    private final boolean system;

    public ChatMessage(String sender, String text, Instant sentAt, boolean system) {
        this.sender = sender;
        this.text = text;
        this.sentAt = sentAt;
        this.system = system;
    }

    public String getSender() { return sender; }
    public String getText() { return text; }
    public Instant getSentAt() { return sentAt; }
    public boolean isSystem() { return system; }
}
