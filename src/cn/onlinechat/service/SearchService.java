package cn.onlinechat.service;

import cn.onlinechat.enums.SearchScope;
import cn.onlinechat.model.SearchHit;

import java.sql.SQLException;

public interface SearchService {
    SearchHit.SearchPage searchMessages(String viewerAccount, String rawQuery, SearchScope scope,
            Integer beforeId) throws SQLException;
}
