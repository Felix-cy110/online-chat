package cn.onlinechat.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 按消息编号升序排列的只读分页结果。向前翻页检查 {@link #hasOlder()}，
 * 增量刷新检查 {@link #hasNewer()}，从搜索定位时两个方向都可能还有消息。
 */
public final class MessagePage {
    private final List<ChatMessage> messages;
    private final boolean hasOlder;
    private final boolean hasNewer;
    // 查询时房间内的最新编号，可能来自临时通知，也可能大于本页末条消息的编号。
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
