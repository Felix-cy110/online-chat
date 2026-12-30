package cn.onlinechat.utils;

public final class HtmlUtils {
    private HtmlUtils() { }

    /** 对用于 HTML 文本或带引号属性的原始内容转义，空值输出空字符串。 */
    public static String escape(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }
}
