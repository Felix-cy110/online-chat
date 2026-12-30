package cn.onlinechat.config;



/** 附件、头像和图片预览的大小限制。文件长度按字节计算，图像边长按像素计算。 */
public final class UploadConfig {
    public static final int MAX_ATTACHMENT_BYTES = 1024 * 1024 * 1024;
    public static final int CHUNK_BYTES = 5 * 1024 * 1024;
    public static final int MAX_AVATAR_BYTES = 5 * 1024 * 1024;
    public static final int AVATAR_SIZE = 256;
    public static final int MAX_AVATAR_DIMENSION = 4096;
    // 压缩文件很小的图片也可能占用大量解码内存，因此生成预览前还要检查边长和总像素数。
    // 超过预览限制的图片仍可作为普通附件下载。
    public static final int MAX_PREVIEW_BYTES = 32 * 1024 * 1024;
    public static final int MAX_IMAGE_DIMENSION = 16000;
    public static final int MAX_IMAGE_PIXELS = 40000000;
    public static final int THUMBNAIL_SIZE = 480;

    private UploadConfig() { }
}
