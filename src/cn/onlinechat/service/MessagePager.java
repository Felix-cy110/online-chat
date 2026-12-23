package cn.onlinechat.service;

import cn.onlinechat.model.ChatMessage;

import java.util.List;

/** 一个聊天室共用一个分页器，游标只在本次聊天室运行期间有效。 */
public final class MessagePager {
    private static final int PAGE_SIZE = 20;
    private ChatMessage lastMessage;
    private long lastId;

    public synchronized Page read(ChatRoom room, String before, String after) {
        if (before != null && after != null) throw new IllegalArgumentException();
        long cursor = before != null ? parse(before) : after != null ? parse(after) : 0;
        List<ChatMessage> messages = room.getMessages();
        int size = messages.size();

        // 快照沿用同一批消息对象。只为上次末条之后的消息递增编号，
        // 即使旧消息从队首淘汰，剩余消息的编号也不变。
        if (size > 0) {
            lastId += size - 1 - messages.lastIndexOf(lastMessage);
            lastMessage = messages.get(size - 1);
        }
        long firstId = lastId - size + 1;
        int from, to;
        if (after != null) {
            from = (int) Math.max(0, Math.min(size, cursor - firstId + 1));
            to = Math.min(size, from + PAGE_SIZE);
        } else {
            to = before == null ? size : (int) Math.max(0, Math.min(size, cursor - firstId));
            from = Math.max(0, to - PAGE_SIZE);
        }
        return new Page(messages.subList(from, to), firstId, firstId + from, to < size);
    }

    private long parse(String value) {
        long id = Long.parseLong(value);
        if (id < 0) throw new IllegalArgumentException();
        return id;
    }

    public static final class Page {
        public final List<ChatMessage> messages;
        public final long oldestId;
        public final long firstId;
        public final boolean hasNewer;

        private Page(List<ChatMessage> messages, long oldestId, long firstId, boolean hasNewer) {
            this.messages = messages;
            this.oldestId = oldestId;
            this.firstId = firstId;
            this.hasNewer = hasNewer;
        }
    }
}
