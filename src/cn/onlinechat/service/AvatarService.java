package cn.onlinechat.service;


import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;

public interface AvatarService {
    boolean hasCustomAvatar(String account);

    String avatarUrl(String account);

    Path resolveFile(String key);

    String save(String account, byte[] rawBytes) throws IOException, SQLException;

    void clear(String account) throws SQLException;
}
