package cn.onlinechat.service;

import cn.onlinechat.model.Attachment;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.sql.SQLException;

/**
 * 管理聊天附件的临时文件、原件和缩略图。调用方负责校验房间权限，
 * 并将进行中的 {@link Upload} 绑定到发起上传的会话。
 */
public interface AttachmentService {
    /**
     * 根据存储键定位文件，不检查文件是否存在。
     *
     * @param file 已取得访问权限的附件
     * @param thumbnail 为 {@code true} 时定位图片缩略图，否则定位原件
     * @return 服务器上的文件路径
     */
    Path path(Attachment file, boolean thumbnail);

    /**
     * 尝试删除原件及对应的图片缩略图。文件清理失败不影响已提交的撤回或注销操作。
     *
     * @param file 待清理的附件，传入 {@code null} 时跳过
     */
    void deleteQuietly(Attachment file);

    /**
     * 为单个文件创建临时存储，并固定本次上传的目标房间。
     *
     * @param roomNo 目标房间号
     * @param name 原始文件名，最多 255 个字符，不能包含路径分隔符
     * @param size 声明的文件总字节数，允许空文件，最大 1 GB
     * @return 用于追加分块、取消或发布的上传任务
     * @throws IllegalArgumentException 文件名或大小不符合要求
     * @throws IOException 无法创建临时文件
     */
    Upload start(String roomNo, String name, int size) throws IOException;

    /** 原件就位后由上传任务调用，负责将附件关联到业务消息。 */
    @FunctionalInterface
    interface Publisher {
        /**
         * 保存包含附件的消息。写入失败时应向调用方抛出异常，以便清理文件。
         *
         * @param attachment 已确定存储键、文件名、大小和媒体类型的附件
         * @throws SQLException 消息或附件信息写入失败
         */
        void publish(Attachment attachment) throws SQLException;
    }

    /** 一次顺序上传。完成或取消后，任务不再接受新的分块。 */
    interface Upload {
        /** @return 本次上传的唯一标识，后续分块请求用它关联同一个任务 */
        String getId();

        /** @return 创建任务时指定的房间号，发布消息时沿用该值 */
        String getRoomNo();

        /**
         * 从输入流读取下一块数据。读写中断时取消整个任务，输入流由调用方关闭。
         *
         * @param offset 本块起始字节偏移量，必须等于已接收的总字节数
         * @param length 本块字节数，通常为 5 MB，最后一块按剩余字节数计算
         * @param in 当前分块的数据流
         * @throws IllegalArgumentException 任务已关闭、分块顺序错误或长度不符
         * @throws IOException 数据提前结束、写入或清理临时文件失败
         */
        void append(int offset, long length, InputStream in) throws IOException;

        /**
         * 关闭任务并删除临时文件，可重复调用。
         *
         * @throws IOException 临时文件删除失败
         */
        void cancel() throws IOException;

        /**
         * 核对总长度，尝试生成缩略图并移动原件，再调用发布回调。
         * 发布失败时清理原件和缩略图。空文件可直接完成，无需追加分块。
         *
         * @param publisher 负责发布附件消息的回调
         * @throws IllegalArgumentException 任务已关闭或文件长度与声明不符
         * @throws IOException 文件校验、移动或清理失败
         * @throws SQLException 回调写入消息失败
         */
        void complete(Publisher publisher) throws IOException, SQLException;
    }
}
