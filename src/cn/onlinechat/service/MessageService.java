package cn.onlinechat.service;

import cn.onlinechat.model.Attachment;
import cn.onlinechat.model.ChatMessage;
import cn.onlinechat.model.Customer;
import cn.onlinechat.model.MessagePage;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

/**
 * 处理公共聊天室、自定义房间和私聊中的消息。空房间号默认指向公共聊天室。
 * 带 {@code sessionId} 的操作从在线会话确定操作者，会话失效时抛出
 * {@link IllegalStateException}。查询点赞版本、点赞列表和撤回记录前，
 * 调用方须先通过 {@link RoomService#checkAccess} 验证访问权限。
 */
public interface MessageService {
    /**
     * 发送文本消息并更新发送者的已读位置。
     *
     * @param sessionId 发送者的在线会话标识
     * @param rawRoomNo 目标房间号
     * @param text 调用方已检查非空并限制长度的正文
     * @param quote 通过 {@link #quote} 获取的同房间原消息，非回复消息传 {@code null}
     * @throws cn.onlinechat.exception.RoomAccessException 发送者无权访问目标房间
     * @throws SQLException 校验权限、写入消息或更新已读位置失败
     */
    void post(String sessionId, String rawRoomNo, String text, ChatMessage.Quote quote) throws SQLException;

    /**
     * 完成上传并向任务绑定的房间发送附件消息。发布时重新校验房间权限，
     * 发布失败时由上传任务清理文件。
     *
     * @param sessionId 发送者的在线会话标识
     * @param upload 已接收全部分块、尚未完成的上传任务
     * @param caption 附在文件标签后的说明，无说明时传空字符串
     * @param quote 同房间的原消息，无引用时传 {@code null}
     * @throws IllegalArgumentException 上传任务已关闭或数据不完整
     * @throws cn.onlinechat.exception.RoomAccessException 发布时发送者已无房间访问权限
     * @throws IOException 完成上传或清理文件失败
     * @throws SQLException 校验权限、保存消息或更新已读位置失败
     */
    void postAttachment(String sessionId, AttachmentService.Upload upload, String caption,
                        ChatMessage.Quote quote) throws IOException, SQLException;

    /**
     * 按消息编号查找附件，并根据附件实际所属的房间校验访问权限。
     *
     * @param id 附件所在的消息编号
     * @param account 请求下载或预览的账号
     * @return 附件元数据，没有附件记录时返回 {@code null}
     * @throws cn.onlinechat.exception.RoomAccessException 账号无权访问附件所属房间
     * @throws SQLException 查询附件或校验权限失败
     */
    Attachment attachment(int id, String account) throws SQLException;

    /**
     * 构建回复引用，只允许引用当前房间内对该用户可见且未撤回的消息。
     *
     * @param rawRoomNo 回复所在房间号
     * @param account 回复者账号
     * @param id 要引用的原消息编号
     * @return 原消息编号、发送时的姓名和正文
     * @throws IllegalArgumentException 房间内无此消息、消息已撤回或已被回复者删除
     * @throws cn.onlinechat.exception.RoomAccessException 回复者无权访问房间
     * @throws SQLException 校验权限或读取原消息失败
     */
    ChatMessage.Quote quote(String rawRoomNo, String account, int id) throws SQLException;

    /**
     * 撤回本人发送的消息，清空正文、移除点赞和附件，在原位置保留撤回提示。
     * 重复撤回同一条消息不会再次执行清理。
     *
     * @param sessionId 撤回者的在线会话标识
     * @param rawRoomNo 消息所在房间号
     * @param id 要撤回的消息编号
     * @throws SecurityException 试图撤回他人的消息
     * @throws IllegalArgumentException 房间内无此消息
     * @throws cn.onlinechat.exception.RoomAccessException 撤回者无权访问房间
     * @throws SQLException 校验权限或保存撤回结果失败
     */
    void recallMessage(String sessionId, String rawRoomNo, int id) throws SQLException;

    /**
     * 在当前用户的消息列表和搜索结果中隐藏这条消息，其他用户的记录保持不变。
     *
     * @param sessionId 查看者的在线会话标识
     * @param rawRoomNo 消息所在房间号
     * @param id 要隐藏的消息编号，重复删除无影响
     * @throws IllegalArgumentException 房间内无此消息
     * @throws cn.onlinechat.exception.RoomAccessException 查看者无权访问房间
     * @throws SQLException 校验权限或保存个人删除记录失败
     */
    void deleteMessageForViewer(String sessionId, String rawRoomNo, int id) throws SQLException;

    /**
     * 批量查询已显示的消息中有哪些被撤回。
     *
     * @param rawRoomNo 已校验访问权限的房间号
     * @param first 起始消息编号，含该值
     * @param last 结束消息编号，含该值
     * @return 已撤回的消息编号及其发送者
     * @throws SQLException 读取撤回记录失败
     */
    Map<Integer, Customer> recalls(String rawRoomNo, int first, int last) throws SQLException;

    /**
     * 设置当前用户对消息的点赞状态。重复提交同一状态不会反转结果或推进版本号。
     *
     * @param sessionId 操作者的在线会话标识
     * @param rawRoomNo 消息所在房间号
     * @param id 消息编号
     * @param liked {@code true} 表示点赞，{@code false} 表示取消点赞
     * @throws IllegalArgumentException 房间内无此消息或消息已撤回
     * @throws cn.onlinechat.exception.RoomAccessException 操作者无权访问房间
     * @throws SQLException 校验权限或更新点赞记录失败
     */
    void setLike(String sessionId, String rawRoomNo, int id, boolean liked) throws SQLException;

    /**
     * 读取客户端轮询使用的版本号。点赞变化、撤回消息和用户改名都可能触发刷新。
     *
     * @param rawRoomNo 已校验访问权限的房间号
     * @return 当前应用实例中该房间的版本号，重启后重新计数
     * @throws SQLException 初始化房间状态失败
     */
    long getLikeVersion(String rawRoomNo) throws SQLException;

    /**
     * 批量查询指定范围的点赞用户，供客户端刷新当前显示的消息。
     *
     * @param rawRoomNo 已校验访问权限的房间号
     * @param first 起始消息编号，含该值
     * @param last 结束消息编号，含该值
     * @return 消息编号到点赞用户列表的映射，省略无人点赞的消息
     * @throws SQLException 读取点赞记录失败
     */
    Map<Integer, List<Customer>> likes(String rawRoomNo, int first, int last) throws SQLException;

    /**
     * 按编号分页读取消息。两个游标都为 {@code null} 时读取最新一页。
     * 首次加载和增量刷新会合并临时通知并更新已读位置，向前翻阅历史时两者都不执行。
     *
     * @param rawRoomNo 要读取的房间号
     * @param account 查看者账号，用于过滤个人删除记录和更新已读位置
     * @param before 只取编号小于此值的历史消息，与 {@code after} 互斥
     * @param after 只取编号大于此值的新增消息，与 {@code before} 互斥
     * @return 按编号升序排列的消息页，每页最多 20 条持久消息，临时通知另计
     * @throws IllegalArgumentException 同时传入两个游标，或游标无法解析为非负整数
     * @throws cn.onlinechat.exception.RoomAccessException 查看者无权访问房间
     * @throws SQLException 校验权限、读取消息或更新已读位置失败
     */
    MessagePage read(String rawRoomNo, String account, String before, String after) throws SQLException;

    /**
     * 从搜索结果跳转时读取目标附近的历史消息，不合并临时通知。
     * 目标不可见时仍返回周围的消息，仅在已读到最新一页时更新已读位置。
     *
     * @param rawRoomNo 目标房间号
     * @param account 查看者账号
     * @param targetId 定位用的消息编号
     * @return 目标及之前最多 10 条、目标之后最多 10 条的消息页，按编号升序排列
     * @throws cn.onlinechat.exception.RoomAccessException 查看者无权访问房间
     * @throws SQLException 校验权限、读取消息或更新已读位置失败
     */
    MessagePage readAround(String rawRoomNo, String account, int targetId) throws SQLException;
}
