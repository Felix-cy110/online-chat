package cn.onlinechat.service;

import cn.onlinechat.model.AccessResult;
import cn.onlinechat.model.ApplyResult;
import cn.onlinechat.model.Customer;
import cn.onlinechat.model.Room;
import cn.onlinechat.model.RoomRequest;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;

/**
 * 管理房间访问、成员关系、加入申请和未读数。参数 {@code rawRoomNo}
 * 按 {@link Room#normalizeRoomNo} 解析，空值默认指向公共聊天室。
 * 带 {@code sessionId} 的操作从在线会话获取身份，会话失效时抛出
 * {@link IllegalStateException}。编辑、审批、移出成员和注销房间还要求房主身份。
 */
public interface RoomService {
    /**
     * 检查访问权限。公共聊天室对所有登录用户开放，私聊限参与双方，
     * 自定义房间要求房间仍开放且查看者是成员。
     *
     * @param rawRoomNo 请求访问的房间号
     * @param account 查看者账号
     * @return 允许时包含房间信息，拒绝时包含 HTTP 状态码、业务错误码和提示信息
     * @throws SQLException 查询房间、成员关系或申请状态失败
     */
    AccessResult checkAccess(String rawRoomNo, String account) throws SQLException;

    /**
     * 执行与 {@link #checkAccess} 相同的检查，适用于无权访问时需中断的操作。
     *
     * @param rawRoomNo 请求访问的房间号
     * @param account 查看者账号
     * @return 允许访问的房间，私聊的房间名为对方的显示姓名
     * @throws cn.onlinechat.exception.RoomAccessException 访问被拒绝，异常中保留检查结果
     * @throws SQLException 查询访问权限失败
     */
    Room requireAccess(String rawRoomNo, String account) throws SQLException;

    /**
     * 统计公共聊天室和自定义房间中他人发送且未撤回的未读消息，跳过当前房间。
     * 缺少已读记录时将游标初始化到最新的持久消息，避免把历史消息全部计为未读。
     *
     * @param account 查看者账号
     * @param userRooms 该用户已加入的房间，可复用 {@link #listUserRooms} 的结果
     * @param rawActiveRoomNo 当前打开的房间号，空值表示正在查看公共聊天室
     * @return 各房间的未读数，仅包含有未读消息的房间。私聊和待审批申请单独统计
     * @throws SQLException 读取或初始化游标、统计未读消息失败
     */
    Map<String, Integer> unreadCountsForRooms(String account, List<Room> userRooms,
            String rawActiveRoomNo) throws SQLException;

    /**
     * 获取房间成员。公共聊天室仅列出在线用户，完整注册用户目录见
     * {@link CustomerService#listMembers()}。私聊列出参与双方，自定义房间将房主排在首位。
     *
     * @param rawRoomNo 调用方已校验访问权限的房间号
     * @return 只读成员列表
     * @throws SQLException 查询房间或成员失败
     */
    List<Customer> getRoomMembers(String rawRoomNo) throws SQLException;

    /**
     * 从 {@link #getRoomMembers} 的结果中筛选在线成员。
     *
     * @param rawRoomNo 调用方已校验访问权限的房间号
     * @return 保持原成员顺序的只读在线列表
     * @throws SQLException 查询房间或成员失败
     */
    List<Customer> getOnlineRoomMembers(String rawRoomNo) throws SQLException;

    /**
     * 从 {@link #getRoomMembers} 的结果中筛选离线成员。
     *
     * @param rawRoomNo 调用方已校验访问权限的房间号
     * @return 只读离线成员列表，公共聊天室返回空列表
     * @throws SQLException 查询房间或成员失败
     */
    List<Customer> getOfflineRoomMembers(String rawRoomNo) throws SQLException;

    /**
     * 创建自定义房间，同时将创建者登记为房主和首位成员。
     *
     * @param sessionId 创建者的在线会话标识
     * @param requestedNo 由 4 到 12 位英文字母或数字组成的房间号，留空自动生成六位数字
     * @param name 房间名称，去除首尾空格后为 1 到 30 个字符
     * @param description 可选简介，最多 200 个字符
     * @return 带有最终房间号的新房间
     * @throws IllegalArgumentException 房间号被占用、属于保留值或房间资料不合规
     * @throws SQLException 分配房间号、保存房间或初始化房间状态失败
     */
    Room createRoom(String sessionId, String requestedNo, String name,
            String description) throws SQLException;

    /**
     * 由房主更新房间资料。资料有变化时向房间发送临时提示。
     *
     * @param sessionId 房主的在线会话标识
     * @param rawRoomNo 要编辑的房间号
     * @param name 新名称，去除首尾空格后为 1 到 30 个字符
     * @param description 新简介，最多 200 个字符，留空清除
     * @param announcement 新公告，最多 500 个字符，留空清除
     * @return 修改后的房间信息
     * @throws cn.onlinechat.exception.RoomAccessException 房间不可管理或操作者不是房主
     * @throws IllegalArgumentException 名称、简介或公告不符合要求
     * @throws SQLException 查询或保存房间信息失败
     */
    Room updateRoom(String sessionId, String rawRoomNo, String name, String description,
            String announcement) throws SQLException;

    /**
     * 提交加入申请。公共聊天室直接返回 {@code ALREADY_MEMBER}，
     * 空房间号或私聊编号返回 {@code NOT_FOUND}。重复申请不会刷新待审批的提交时间。
     *
     * @param sessionId 申请人的在线会话标识
     * @param roomNo 用户填写的房间号
     * @return 本次申请的处理结果，找到房间时附带房间信息
     * @throws SQLException 查询房间或保存申请失败
     */
    ApplyResult applyToJoin(String sessionId, String roomNo) throws SQLException;

    /**
     * 由申请人撤销待审批的申请，或移除已被拒绝的申请记录。
     *
     * @param sessionId 申请人的在线会话标识
     * @param roomNo 申请对应的房间号
     * @return 删除了一条符合条件的记录时为 {@code true}
     * @throws SQLException 删除申请记录失败
     */
    boolean cancelOrDismissRequest(String sessionId, String roomNo) throws SQLException;

    /**
     * 通过待审批的申请，将成员的已读位置设为加入时的最新消息。
     *
     * @param sessionId 房主的在线会话标识
     * @param rawRoomNo 申请对应的房间号
     * @param targetAccount 申请人账号
     * @return 获准加入的用户，无待审批记录或申请人已不存在时返回 {@code null}
     * @throws cn.onlinechat.exception.RoomAccessException 房间不可管理或操作者不是房主
     * @throws SQLException 审批申请、登记成员或初始化已读位置失败
     */
    Customer approveRequest(String sessionId, String rawRoomNo, String targetAccount) throws SQLException;

    /**
     * 将待审批的申请标记为已拒绝，保留结果供申请人查看。
     *
     * @param sessionId 房主的在线会话标识
     * @param rawRoomNo 申请对应的房间号
     * @param targetAccount 申请人账号
     * @return 状态已更新时为 {@code true}，无待审批申请时为 {@code false}
     * @throws cn.onlinechat.exception.RoomAccessException 房间不可管理或操作者不是房主
     * @throws SQLException 校验房主身份或更新申请失败
     */
    boolean rejectRequest(String sessionId, String rawRoomNo, String targetAccount) throws SQLException;

    /**
     * 移出指定成员，清除其已读记录并保留被移出状态，供后续访问时说明原因。
     *
     * @param sessionId 房主的在线会话标识
     * @param rawRoomNo 成员所在的房间号
     * @param targetAccount 要移出的成员账号
     * @return 被移出的用户，目标不在房间内时返回 {@code null}
     * @throws cn.onlinechat.exception.RoomAccessException 房间不可管理或操作者不是房主
     * @throws IllegalArgumentException 房主试图移出自己
     * @throws SQLException 查询或移出成员失败
     */
    Customer kickMember(String sessionId, String rawRoomNo, String targetAccount) throws SQLException;

    /**
     * 普通成员主动退出自定义房间，同时移除自己的申请和已读记录。
     *
     * @param sessionId 退出者的在线会话标识
     * @param rawRoomNo 要退出的房间号
     * @return 成员记录已删除时为 {@code true}
     * @throws cn.onlinechat.exception.RoomAccessException 当前用户无权访问该房间
     * @throws IllegalArgumentException 目标是公共聊天室、私聊或当前用户自己的房间
     * @throws SQLException 校验权限或清理成员记录失败
     */
    boolean leaveRoom(String sessionId, String rawRoomNo) throws SQLException;

    /**
     * 注销自定义房间，清除消息及成员等关联数据，保留已关闭的房间记录。
     * 数据库提交后再尝试删除磁盘上的附件。
     *
     * @param sessionId 房主的在线会话标识
     * @param rawRoomNo 要注销的房间号
     * @return 注销前的房间信息，供调用方展示原房间名称等内容
     * @throws cn.onlinechat.exception.RoomAccessException 房间不可管理或操作者不是房主
     * @throws SQLException 校验房主身份或注销房间失败
     */
    Room dissolveRoom(String sessionId, String rawRoomNo) throws SQLException;

    /**
     * 列出用户创建或加入且仍开放的自定义房间。
     *
     * @param account 成员账号
     * @return 按创建时间倒序排列的房间列表，不含公共聊天室和私聊
     * @throws SQLException 查询房间列表失败
     */
    List<Room> listUserRooms(String account) throws SQLException;

    /**
     * 按房间统计该房主需要处理的加入申请。
     *
     * @param account 房主账号
     * @return 房间号到待审批数量的映射，仅包含有待审批申请的开放房间
     * @throws SQLException 统计待审批申请失败
     */
    Map<String, Integer> pendingRequestCountsForOwner(String account) throws SQLException;

    /**
     * 为房主加载单个房间的待审批列表。
     *
     * @param rawRoomNo 要查看的房间号
     * @param viewerAccount 查看者账号
     * @return 按申请时间先后排列的列表，房间不可管理或查看者不是房主时返回空列表
     * @throws SQLException 查询房间或待审批记录失败
     */
    List<RoomRequest> listPendingRequestsForRoom(String rawRoomNo, String viewerAccount) throws SQLException;

    /**
     * 从申请人视角查询仍开放房间的待审批及已拒绝申请。
     *
     * @param account 申请人账号
     * @return 按申请时间倒序排列的记录
     * @throws SQLException 查询个人申请失败
     */
    List<RoomRequest> listUserApplications(String account) throws SQLException;
}
