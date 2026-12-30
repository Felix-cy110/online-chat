package cn.onlinechat.service.impl;

import cn.onlinechat.config.ChatConfig;
import cn.onlinechat.dao.DmDao;
import cn.onlinechat.dao.MessageDao;
import cn.onlinechat.dao.RoomDao;
import cn.onlinechat.enums.SearchScope;
import cn.onlinechat.model.DmConversation;
import cn.onlinechat.model.Room;
import cn.onlinechat.model.SearchHit;
import cn.onlinechat.service.SearchService;
import cn.onlinechat.utils.TextUtils;

import java.sql.SQLException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public final class SearchServiceImpl implements SearchService {
    private final RoomDao roomDao;
    private final DmDao dmDao;
    private final MessageDao messageDao;

    public SearchServiceImpl(RoomDao roomDao, DmDao dmDao, MessageDao messageDao) {
        this.roomDao = roomDao;
        this.dmDao = dmDao;
        this.messageDao = messageDao;
    }

    @Override
    public SearchHit.SearchPage searchMessages(String viewerAccount, String rawQuery, SearchScope scope, Integer beforeId) throws SQLException {
        String query = TextUtils.trimToEmpty(rawQuery);
        if (query.isEmpty()) {
            return new SearchHit.SearchPage(Collections.emptyList(), false);
        }
        query = TextUtils.truncate(query, ChatConfig.MAX_QUERY_LENGTH);
        boolean includePublic = scope.includes(SearchScope.PUBLIC);
        Map<String, SearchHit.Channel> allowed = new LinkedHashMap<>();
        if (scope.includes(SearchScope.ROOM)) {
            for (Room room : roomDao.listUserRooms(viewerAccount)) {
                if (room.isCustomRoom()) {
                    allowed.put(room.getRoomNo(), new SearchHit.Channel(room.getRoomNo(), SearchScope.ROOM.getValue(), room.getName()));
                }
            }
        }
        if (scope.includes(SearchScope.DM)) {
            for (DmConversation dm : dmDao.listAllUserDms(viewerAccount)) {
                allowed.put(dm.getDmNo(), new SearchHit.Channel(dm.getDmNo(), SearchScope.DM.getValue(), dm.getPeerName()));
            }
        }
        return messageDao.search(viewerAccount, query, includePublic, allowed, beforeId, ChatConfig.SEARCH_PAGE_SIZE);
    }
}
