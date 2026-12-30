package cn.onlinechat.service.impl;

import cn.onlinechat.config.UploadConfig;
import cn.onlinechat.dao.AvatarDao;
import cn.onlinechat.service.AvatarService;
import cn.onlinechat.utils.TextUtils;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.regex.Pattern;

public final class AvatarServiceImpl implements AvatarService {
    private static final Pattern UUID_PATTERN = Pattern.compile(
            "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$");

    private final Path dir;
    private final AvatarDao avatarDao;
    private final String contextPath;
    private final ConcurrentMap<String, String> keys = new ConcurrentHashMap<>();

    public AvatarServiceImpl(Path dir, AvatarDao avatarDao, String contextPath) throws IOException, SQLException {
        this.dir = Files.createDirectories(dir);
        this.avatarDao = avatarDao;
        this.contextPath = TextUtils.orEmpty(contextPath);
        loadExisting();
    }

    private void loadExisting() throws SQLException {
        for (Map.Entry<String, String> entry : avatarDao.loadKeys().entrySet()) {
            Path file = resolveFile(entry.getValue());
            if (entry.getKey() != null && file != null && Files.isRegularFile(file)) {
                keys.put(entry.getKey(), entry.getValue());
            }
        }
    }

    private String keyOf(String account) {
        return account == null ? null : keys.get(account);
    }

    @Override
    public boolean hasCustomAvatar(String account) {
        return keyOf(account) != null;
    }

    @Override
    public String avatarUrl(String account) {
        String key = keyOf(account);
        if (key == null) return null;
        return contextPath + "/avatar?k=" + key;
    }

    @Override
    public Path resolveFile(String key) {
        if (key == null || !UUID_PATTERN.matcher(key).matches()) return null;
        return dir.resolve(key + ".png");
    }

    @Override
    public synchronized String save(String account, byte[] rawBytes) throws IOException, SQLException {
        if (account == null || account.isEmpty()) throw new IllegalArgumentException("账号无效");
        if (rawBytes == null || rawBytes.length == 0) {
            throw new IllegalArgumentException("请选择要上传的图片。");
        }
        if (rawBytes.length > UploadConfig.MAX_AVATAR_BYTES) {
            throw new IllegalArgumentException("头像图片不能超过 5 MB。");
        }
        BufferedImage source = decodeSafe(rawBytes);
        if (source == null) {
            throw new IllegalArgumentException("图片格式不支持或已损坏，请选择 PNG、JPG 或 GIF 图片。");
        }
        BufferedImage normalized = normalizeSquare(source);
        String newKey = UUID.randomUUID().toString();
        Path newFile = dir.resolve(newKey + ".png");
        boolean committed = false;
        String oldKey = keys.get(account);
        try {
            if (!ImageIO.write(normalized, "png", newFile.toFile())) {
                throw new IOException("无法写入头像 PNG 文件");
            }
            avatarDao.upsertKey(account, newKey);
            committed = true;
            keys.put(account, newKey);
            if (oldKey != null && !oldKey.equals(newKey)) {
                deleteQuietly(oldKey);
            }
            return contextPath + "/avatar?k=" + newKey;
        } finally {
            if (!committed) {
                try { Files.deleteIfExists(newFile); } catch (IOException ignored) { }
            }
        }
    }

    @Override
    public synchronized void clear(String account) throws SQLException {
        if (account == null || account.isEmpty()) return;
        avatarDao.delete(account);
        String oldKey = keys.remove(account);
        if (oldKey != null) {
            deleteQuietly(oldKey);
        }
    }

    private BufferedImage decodeSafe(byte[] rawBytes) {
        try (ImageInputStream stream = ImageIO.createImageInputStream(new ByteArrayInputStream(rawBytes))) {
            if (stream == null) return null;
            Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) return null;
            ImageReader reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!format.matches("png|jpeg|gif")) return null;
                reader.setInput(stream, true, true);
                int w = reader.getWidth(0);
                int h = reader.getHeight(0);
                if (w <= 0 || h <= 0 || w > UploadConfig.MAX_AVATAR_DIMENSION || h > UploadConfig.MAX_AVATAR_DIMENSION) return null;
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }

    private BufferedImage normalizeSquare(BufferedImage source) {
        int w = source.getWidth();
        int h = source.getHeight();
        int side = Math.min(w, h);
        int sx = (w - side) / 2;
        int sy = (h - side) / 2;
        BufferedImage output = new BufferedImage(UploadConfig.AVATAR_SIZE, UploadConfig.AVATAR_SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = output.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.drawImage(source, 0, 0, UploadConfig.AVATAR_SIZE, UploadConfig.AVATAR_SIZE, sx, sy, sx + side, sy + side, null);
        } finally {
            g.dispose();
        }
        return output;
    }

    private void deleteQuietly(String key) {
        Path file = resolveFile(key);
        if (file == null) return;
        try { Files.deleteIfExists(file); } catch (IOException ignored) { }
    }
}
