package cn.onlinechat.utils;

public final class TextUtils {
    private TextUtils() { }

    public static String orEmpty(String value) {
        return value == null ? "" : value;
    }

    public static String trimToEmpty(String value) {
        return orEmpty(value).trim();
    }

    public static String normalizeMultiline(String value) {
        return orEmpty(value).replace("\r\n", "\n").trim();
    }

    public static String truncate(String value, int maxLength) {
        return value.length() > maxLength ? value.substring(0, maxLength) : value;
    }
}
