package cn.onlinechat.utils;

import cn.onlinechat.model.Room;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

public final class UrlUtils {
    private UrlUtils() { }

    /** 按 UTF-8 编码单个表单参数值，空格会编码为加号。 */
    public static String encode(String value) throws UnsupportedEncodingException {
        return URLEncoder.encode(value, StandardCharsets.UTF_8.name());
    }

    // 普通跳转到公共聊天室时沿用无参数的首页地址。
    public static String roomUrl(String contextPath, String roomNo) throws UnsupportedEncodingException {
        String home = contextPath + "/chatForm.jsp";
        return Room.PUBLIC_NO.equals(roomNo) ? home : home + "?room=" + encode(roomNo);
    }

    // 搜索定位链接始终带上房间号，包括公共聊天室。
    public static String messageUrl(String contextPath, String roomNo, int messageId) throws UnsupportedEncodingException {
        return contextPath + "/chatForm.jsp?room=" + encode(roomNo) + "&jump=" + messageId;
    }
}
