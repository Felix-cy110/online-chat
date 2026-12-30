package cn.onlinechat.service.impl;

import cn.onlinechat.config.ChatConfig;
import cn.onlinechat.dao.MessageDao;
import cn.onlinechat.model.ChatMessage;
import cn.onlinechat.model.MessagePage;

import java.sql.SQLException;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

final class MessagePager {
    private static final int PAGE_SIZE = ChatConfig.MESSAGE_PAGE_SIZE;
    private final MessageDao dao;

    MessagePager(MessageDao dao) {
        this.dao = dao;
    }

    MessagePage read(String roomNo, String viewerAccount, String before, String after, int latestId, List<ChatMessage> notices) throws SQLException {
        if (before != null && after != null) throw new IllegalArgumentException();
        boolean forward = after != null;
        Integer cursor = null;
        if (before != null || forward) {
            cursor = Integer.valueOf(forward ? after : before);
            if (cursor < 0) throw new IllegalArgumentException();
        }
        // 轮询时若聊天室没有变化，不必访问 Access。
        if (forward && cursor >= latestId) return new MessagePage(Collections.emptyList(), false, false, latestId);
        List<ChatMessage> rows = dao.read(roomNo, viewerAccount, cursor, forward, PAGE_SIZE);
        boolean more = rows.size() > PAGE_SIZE;
        if (more) rows.remove(PAGE_SIZE);
        if (!forward) Collections.reverse(rows);

        // 临时提示只在首次显示和增量刷新时合并，不占历史页的 20 个名额。
        if (before == null && !notices.isEmpty()) {
            int lower = forward ? cursor : more ? rows.get(0).getId() : 0;
            int upper = forward && more ? rows.get(rows.size() - 1).getId() : latestId;
            for (ChatMessage notice : notices) {
                if (notice.getId() > lower && notice.getId() <= upper) rows.add(notice);
            }
            rows.sort(Comparator.comparingInt(ChatMessage::getId));
        }
        return new MessagePage(rows, !forward && more, forward && more, latestId);
    }

    MessagePage readAround(String roomNo, String viewerAccount, int targetId, int latestId) throws SQLException {
        return dao.readAround(roomNo, viewerAccount, targetId, PAGE_SIZE / 2, latestId);
    }
}
