package cn.onlinechat.service;

import cn.onlinechat.model.Attachment;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.sql.SQLException;

public interface AttachmentService {
    Path path(Attachment file, boolean thumbnail);

    void deleteQuietly(Attachment file);

    Upload start(String roomNo, String name, int size) throws IOException;

    @FunctionalInterface
    interface Publisher {
        void publish(Attachment attachment) throws SQLException;
    }

    interface Upload {
        String getId();

        String getRoomNo();

        void append(int offset, long length, InputStream in) throws IOException;

        void cancel() throws IOException;

        /** 原文件就位后执行发布操作，发布失败时删除文件和缩略图。 */
        void complete(Publisher publisher) throws IOException, SQLException;
    }
}
