package cn.onlinechat.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class MessagePage {
    private final List<ChatMessage> messages;
    private final boolean hasOlder;
    private final boolean hasNewer;
    private final int latestId;

    public MessagePage(List<ChatMessage> messages, boolean hasOlder, boolean hasNewer, int latestId) {
        this.messages = Collections.unmodifiableList(new ArrayList<>(messages));
        this.hasOlder = hasOlder;
        this.hasNewer = hasNewer;
        this.latestId = latestId;
    }

    public List<ChatMessage> getMessages() { return messages; }
    public boolean hasOlder() { return hasOlder; }
    public boolean hasNewer() { return hasNewer; }
    public int getLatestId() { return latestId; }
}
