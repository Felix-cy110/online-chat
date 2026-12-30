package cn.onlinechat.model;

import java.util.Locale;
import java.util.UUID;

public final class Attachment {
    private final String key;
    private final String name;
    private final int size;
    private final String type;

    public Attachment(String key, String name, int size, String type) {
        this.key = UUID.fromString(key).toString();
        this.name = name;
        this.size = size;
        this.type = type;
    }

    public String getKey() { return key; }
    public String getName() { return name; }
    public int getSize() { return size; }
    public String getType() { return type; }

    public boolean isImage() {
        return "image/png".equals(type) || "image/jpeg".equals(type) || "image/gif".equals(type);
    }

    public String label() {
        return (isImage() ? "[图片] " : "[文件] ") + name;
    }

    public String displaySize() {
        if (size < 1024) return size + " B";
        if (size < 1024 * 1024) return String.format(Locale.ROOT, "%.1f KB", size / 1024.0);
        return String.format(Locale.ROOT, "%.1f MB", size / 1048576.0);
    }
}
