package cn.onlinechat.service;

import cn.onlinechat.enums.SearchScope;
import cn.onlinechat.model.SearchHit;

import java.sql.SQLException;

/** 在查看者有权访问的公共聊天室、自定义房间和私聊中搜索消息。 */
public interface SearchService {
    /**
     * 在消息正文和附件名中匹配关键词，忽略大小写，排除已撤回及查看者已删除的消息。
     * 继续翻页时传入本页最后一条结果的消息编号。
     *
     * @param viewerAccount 当前查看者的账号
     * @param rawQuery 原始关键词，去除首尾空格后最多取前 100 个字符，为空时返回空页
     * @param scope 搜索范围，{@link SearchScope#ALL} 表示全部可访问的会话
     * @param beforeId 仅查询编号小于此值的消息，首页传 {@code null}
     * @return 按消息编号倒序排列的结果，每页最多 30 条，附带是否还有下一页的标记
     * @throws SQLException 查询可访问的会话或检索消息失败
     */
    SearchHit.SearchPage searchMessages(String viewerAccount, String rawQuery, SearchScope scope,
            Integer beforeId) throws SQLException;
}
