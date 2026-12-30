package cn.onlinechat.service.impl;

import cn.onlinechat.config.UploadConfig;
import cn.onlinechat.model.Attachment;
import cn.onlinechat.service.AttachmentService;

import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.sql.SQLException;
import java.util.Iterator;
import java.util.Locale;
import java.util.UUID;

public final class AttachmentServiceImpl implements AttachmentService {
    private static final String BINARY = "application/octet-stream";
    private final Path files;
    private final Path images;
    private final Path staging;

    public AttachmentServiceImpl(Path root) throws IOException {
        files = Files.createDirectories(root.resolve("files"));
        images = Files.createDirectories(root.resolve("images"));
        staging = Files.createDirectories(root.resolve("pending"));
    }

    @Override
    public Path path(Attachment file, boolean thumbnail) {
        if (thumbnail) return images.resolve(file.getKey() + ".thumb.png");
        return (file.isImage() ? images : files).resolve(file.getKey());
    }

    @Override
    public void deleteQuietly(Attachment file) {
        if (file == null) return;
        try { Files.deleteIfExists(path(file, false)); } catch (IOException ignored) { }
        if (file.isImage()) {
            try { Files.deleteIfExists(path(file, true)); } catch (IOException ignored) { }
        }
    }

    @Override
    public Upload start(String roomNo, String name, int size) throws IOException {
        return new FileUpload(roomNo, name, size);
    }

    private final class FileUpload implements Upload {
        private final String id = UUID.randomUUID().toString();
        private final String roomNo;
        private final String name;
        private final int size;
        private final Path part;
        private int received;
        private boolean closed;

        private FileUpload(String roomNo, String name, int size) throws IOException {
            if (size < 0 || size > UploadConfig.MAX_ATTACHMENT_BYTES || name == null || name.trim().isEmpty() || name.length() > 255
                    || name.contains("/") || name.contains("\\") || name.matches(".*[\\p{Cntrl}].*")
                    || name.contains("\r") || name.contains("\n")) throw new IllegalArgumentException();
            this.roomNo = roomNo;
            this.name = name;
            this.size = size;
            part = Files.createFile(staging.resolve(id + ".part"));
        }

        @Override
        public String getId() { return id; }

        @Override
        public String getRoomNo() { return roomNo; }

        // 不接受重复、跳号或长度不符的分块，也不把整个文件读进堆内存。
        @Override
        public synchronized void append(int offset, long length, InputStream in) throws IOException {
            int expected = Math.min(UploadConfig.CHUNK_BYTES, size - received);
            if (closed || offset != received || expected == 0 || length != expected) throw new IllegalArgumentException();
            try (OutputStream out = Files.newOutputStream(part, StandardOpenOption.APPEND)) {
                byte[] buffer = new byte[65536];
                int left = expected;
                while (left > 0) {
                    int count = in.read(buffer, 0, Math.min(left, buffer.length));
                    if (count < 0) throw new IOException("分块传输中断");
                    out.write(buffer, 0, count);
                    left -= count;
                }
                received += expected;
            } catch (IOException failure) {
                cancel();
                throw failure;
            }
        }

        @Override
        public synchronized void cancel() throws IOException {
            closed = true;
            Files.deleteIfExists(part);
        }

        @Override
        public synchronized void complete(Publisher publisher) throws IOException, SQLException {
            if (closed || received != size || Files.size(part) != size) throw new IllegalArgumentException();
            closed = true;
            Path thumb = images.resolve(id + ".thumb.png");
            Path saved = null;
            boolean committed = false;
            try {
                String type = thumbnail(part, thumb);
                Attachment file = new Attachment(id, name, size, type);
                saved = Files.move(part, path(file, false));
                publisher.publish(file);
                committed = true;
            } finally {
                if (!committed) {
                    Files.deleteIfExists(part);
                    if (saved != null) Files.deleteIfExists(saved);
                    Files.deleteIfExists(thumb);
                }
            }
        }
    }

    // 仅对解码器识别的常见位图生成缩略图，超大图片和其他格式按普通附件发送。
    private static String thumbnail(Path input, Path output) throws IOException {
        if (Files.size(input) > UploadConfig.MAX_PREVIEW_BYTES) return BINARY;
        try (ImageInputStream source = ImageIO.createImageInputStream(input.toFile())) {
            if (source == null) return BINARY;
            Iterator<ImageReader> readers = ImageIO.getImageReaders(source);
            if (!readers.hasNext()) return BINARY;
            ImageReader reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!format.matches("jpeg|png|gif")) return BINARY;
                reader.setInput(source, true, true);
                int w = reader.getWidth(0), h = reader.getHeight(0);
                if (w <= 0 || h <= 0 || w > UploadConfig.MAX_IMAGE_DIMENSION || h > UploadConfig.MAX_IMAGE_DIMENSION
                        || (long) w * h > UploadConfig.MAX_IMAGE_PIXELS) return BINARY;
                int side = UploadConfig.THUMBNAIL_SIZE;
                int sample = (Math.max(w, h) + side - 1) / side;
                ImageReadParam param = reader.getDefaultReadParam();
                param.setSourceSubsampling(sample, sample, 0, 0);
                BufferedImage preview = reader.read(0, param);
                if (ImageIO.write(preview, "png", output.toFile())) return "image/" + format;
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException invalidImage) {
            // 图片损坏或解码器不支持时仍保留原文件用于下载。
        }
        Files.deleteIfExists(output);
        return BINARY;
    }
}
