package cn.onlinechat.service;


import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;

/** 管理账号对应的自定义头像。每次更换头像都生成新文件标识，让客户端能区分新旧图片。 */
public interface AvatarService {
    /**
     * 查询缓存中是否有该账号的头像记录。
     *
     * @param account 用户账号
     * @return 已关联自定义头像时为 {@code true}
     */
    boolean hasCustomAvatar(String account);

    /**
     * 获取可直接用于页面展示的头像地址。
     *
     * @param account 用户账号
     * @return 包含应用上下文路径的地址，无自定义头像时返回 {@code null}
     */
    String avatarUrl(String account);

    /**
     * 将头像标识解析为本地 PNG 路径，调用方仍需检查文件是否存在。
     *
     * @param key 头像地址中的小写 UUID
     * @return 文件路径，标识为空或格式不符时返回 {@code null}
     */
    Path resolveFile(String key);

    /**
     * 将图片首帧居中裁成正方形，缩放为 256 × 256 的 PNG。
     * 新头像记录保存成功后才替换缓存并尝试清理旧文件。
     *
     * @param account 要更换头像的账号
     * @param rawBytes PNG、JPEG 或 GIF 原始数据，最大 5 MB
     * @return 新头像的访问地址，格式与 {@link #avatarUrl(String)} 一致
     * @throws IllegalArgumentException 账号为空，或图片大小、尺寸、格式或内容无效
     * @throws IOException 无法写入新头像文件
     * @throws SQLException 无法保存账号与头像的关联
     */
    String save(String account, byte[] rawBytes) throws IOException, SQLException;

    /**
     * 删除自定义头像关联并尝试清理旧文件，之后由页面展示默认头像。
     *
     * @param account 要清除头像的账号，空账号直接跳过
     * @throws SQLException 删除头像记录失败
     */
    void clear(String account) throws SQLException;
}
