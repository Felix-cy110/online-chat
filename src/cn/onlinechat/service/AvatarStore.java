package cn.onlinechat.service;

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
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Iterator;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.regex.Pattern;

public final class AvatarStore {
    public static final int MAX_UPLOAD_BYTES = 5 * 1024 * 1024;
    public static final int AVATAR_SIZE = 256;
    private static final int MAX_DIMENSION = 4096;
    private static final Pattern UUID_PATTERN = Pattern.compile(
            "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$");
    private static volatile AvatarStore instance;

    private final Path dir;
    private final String jdbcUrl;
    private final String contextPath;
    private final ConcurrentMap<String, String> keys = new ConcurrentHashMap<>();

    public AvatarStore(Path dir, String jdbcUrl, String contextPath) throws IOException, SQLException {
        this.dir = Files.createDirectories(dir);
        this.jdbcUrl = jdbcUrl;
        this.contextPath = contextPath == null ? "" : contextPath;
        loadExisting();
    }

    public static void install(AvatarStore store) {
        instance = store;
    }

    public static AvatarStore current() {
        return instance;
    }

    private void loadExisting() throws SQLException {
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("SELECT ACCOUNT, AVATAR_KEY FROM T_AVATAR")) {
            while (rows.next()) {
                String account = rows.getString("ACCOUNT");
                String key = rows.getString("AVATAR_KEY");
                Path file = resolveFile(key);
                if (account != null && file != null && Files.isRegularFile(file)) {
                    keys.put(account, key);
                }
            }
        }
    }

    public String keyOf(String account) {
        return account == null ? null : keys.get(account);
    }

    public boolean hasCustomAvatar(String account) {
        return keyOf(account) != null;
    }

    public String avatarUrl(String account) {
        String key = keyOf(account);
        if (key == null) return null;
        return contextPath + "/avatar?k=" + key;
    }

    public Path resolveFile(String key) {
        if (key == null || !UUID_PATTERN.matcher(key).matches()) return null;
        return dir.resolve(key + ".png");
    }

    public synchronized String save(String account, byte[] rawBytes) throws IOException, SQLException {
        if (account == null || account.isEmpty()) throw new IllegalArgumentException("账号无效");
        if (rawBytes == null || rawBytes.length == 0) {
            throw new IllegalArgumentException("请选择要上传的图片。");
        }
        if (rawBytes.length > MAX_UPLOAD_BYTES) {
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
            upsertKey(account, newKey);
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

    public synchronized void clear(String account) throws SQLException {
        if (account == null || account.isEmpty()) return;
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement delete = connection.prepareStatement("DELETE FROM T_AVATAR WHERE ACCOUNT = ?")) {
            delete.setString(1, account);
            delete.executeUpdate();
        }
        String oldKey = keys.remove(account);
        if (oldKey != null) {
            deleteQuietly(oldKey);
        }
    }

    private void upsertKey(String account, String key) throws SQLException {
        Timestamp now = Timestamp.from(Instant.now());
        try (Connection connection = DriverManager.getConnection(jdbcUrl)) {
            connection.setAutoCommit(false);
            try {
                boolean exists;
                try (PreparedStatement query = connection.prepareStatement(
                        "SELECT ACCOUNT FROM T_AVATAR WHERE ACCOUNT = ?")) {
                    query.setString(1, account);
                    try (ResultSet rows = query.executeQuery()) {
                        exists = rows.next();
                    }
                }
                if (exists) {
                    try (PreparedStatement update = connection.prepareStatement(
                            "UPDATE T_AVATAR SET AVATAR_KEY = ?, UPDATED_AT = ? WHERE ACCOUNT = ?")) {
                        update.setString(1, key);
                        update.setTimestamp(2, now);
                        update.setString(3, account);
                        if (update.executeUpdate() != 1) throw new SQLException("头像记录未能更新");
                    }
                } else {
                    try (PreparedStatement insert = connection.prepareStatement(
                            "INSERT INTO T_AVATAR (ACCOUNT, AVATAR_KEY, UPDATED_AT) VALUES (?, ?, ?)")) {
                        insert.setString(1, account);
                        insert.setString(2, key);
                        insert.setTimestamp(3, now);
                        if (insert.executeUpdate() != 1) throw new SQLException("头像记录未能保存");
                    }
                }
                connection.commit();
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                throw failure;
            }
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
                if (w <= 0 || h <= 0 || w > MAX_DIMENSION || h > MAX_DIMENSION) return null;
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
        BufferedImage output = new BufferedImage(AVATAR_SIZE, AVATAR_SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = output.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.drawImage(source, 0, 0, AVATAR_SIZE, AVATAR_SIZE, sx, sy, sx + side, sy + side, null);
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
