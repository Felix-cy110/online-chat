package cn.onlinechat.config;



/** 登录、临时通知和消息查询的公共配置，时间单位见各常量名。 */
public final class ChatConfig {
    public static final int LOGIN_TOKEN_SECONDS = 30 * 24 * 60 * 60;
    // 被替换的会话只需短期保留，用于向旧页面说明下线原因，同时限制记录总数。
    public static final long DISPLACED_SESSION_MILLIS = 2L * 60 * 60 * 1000;
    public static final int MAX_DISPLACED_SESSIONS = 500;
    public static final int NOTICE_SECONDS = 60;
    // 历史消息按此数量分页，临时通知在分页后合并。
    public static final int MESSAGE_PAGE_SIZE = 20;
    public static final int SEARCH_PAGE_SIZE = 30;
    public static final int MAX_QUERY_LENGTH = 100;
    public static final int MAX_MESSAGE_LENGTH = 500;

    private ChatConfig() { }
}
