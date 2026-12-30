package cn.onlinechat.config;



public final class UploadConfig {
    public static final int MAX_ATTACHMENT_BYTES = 1024 * 1024 * 1024;
    public static final int CHUNK_BYTES = 5 * 1024 * 1024;
    public static final int MAX_AVATAR_BYTES = 5 * 1024 * 1024;
    public static final int AVATAR_SIZE = 256;
    public static final int MAX_AVATAR_DIMENSION = 4096;
    public static final int MAX_PREVIEW_BYTES = 32 * 1024 * 1024;
    public static final int MAX_IMAGE_DIMENSION = 16000;
    public static final int MAX_IMAGE_PIXELS = 40000000;
    public static final int THUMBNAIL_SIZE = 480;

    private UploadConfig() { }
}
