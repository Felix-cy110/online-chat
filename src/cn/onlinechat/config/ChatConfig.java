package cn.onlinechat.config;



public final class ChatConfig {
    public static final int LOGIN_TOKEN_SECONDS = 30 * 24 * 60 * 60;
    public static final long DISPLACED_SESSION_MILLIS = 2L * 60 * 60 * 1000;
    public static final int MAX_DISPLACED_SESSIONS = 500;
    public static final int NOTICE_SECONDS = 60;
    public static final int MESSAGE_PAGE_SIZE = 20;
    public static final int SEARCH_PAGE_SIZE = 30;
    public static final int MAX_QUERY_LENGTH = 100;
    public static final int MAX_MESSAGE_LENGTH = 500;

    private ChatConfig() { }
}
