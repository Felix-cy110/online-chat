package cn.onlinechat.utils;

public final class TextUtils {
    private TextUtils() { }

    /** 只将 null 转为空字符串，保留密码等输入中的首尾空格。 */
    public static String orEmpty(String value) {
        return value == null ? "" : value;
    }

    public static String trimToEmpty(String value) {
        return orEmpty(value).trim();
    }

    /** 将表单中的 CRLF 换行转为 LF，去除首尾空白并保留正文内部的换行。 */
    public static String normalizeMultiline(String value) {
        return orEmpty(value).replace("\r\n", "\n").trim();
    }

    /** 按 Java 字符串长度截断，调用方需先处理空值。 */
    public static String truncate(String value, int maxLength) {
        return value.length() > maxLength ? value.substring(0, maxLength) : value;
    }
}
