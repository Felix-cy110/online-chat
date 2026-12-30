package cn.onlinechat;

import cn.onlinechat.config.ApplicationConfig;
import cn.onlinechat.enums.ApplyOutcome;
import cn.onlinechat.enums.RoomRequestStatus;
import cn.onlinechat.enums.SearchScope;
import cn.onlinechat.exception.ValidationException;
import cn.onlinechat.model.Attachment;
import cn.onlinechat.model.ChatMessage;
import cn.onlinechat.model.Customer;
import cn.onlinechat.model.MessagePage;
import cn.onlinechat.model.Room;
import cn.onlinechat.service.AttachmentService;
import cn.onlinechat.service.MessageService;
import cn.onlinechat.service.RoomService;
import cn.onlinechat.utils.HtmlUtils;
import cn.onlinechat.utils.TextUtils;
import cn.onlinechat.utils.UrlUtils;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** make test 在两个独立的 JVM 中依次写入、重开同一个临时 Access 库。 */
public final class ServiceRegressionTest {
    private static final String ROOM = "team01";
    private final ApplicationConfig app;
    private final RoomService rooms;
    private final MessageService messages;

    public static void main(String[] args) throws Exception {
        Path directory = Paths.get(args[0]);
        if ("exercise".equals(args[1])) {
            Files.createDirectory(directory);
            utilities();
            ServiceRegressionTest test = new ServiceRegressionTest(directory);
            test.customersAndPresence();
            test.roomLifecycle();
            test.directMessages();
            test.concurrentPaging();
            System.out.println("通过账号、在线状态、房间、附件、私聊和并发分页测试");
        } else if ("restart".equals(args[1])) {
            new ServiceRegressionTest(directory).restart();
            System.out.println("通过独立进程重启和持久化测试");
        } else {
            throw new IllegalArgumentException("未知测试阶段");
        }
    }

    private ServiceRegressionTest(Path directory) throws Exception {
        app = new ApplicationConfig(directory, null, "/online-chat");
        rooms = app.rooms();
        messages = app.messages();
    }

    private static void utilities() throws Exception {
        check(TextUtils.trimToEmpty(null).isEmpty(), "空字段");
        check(" a ".equals(TextUtils.orEmpty(" a ")), "原样保留密码等字段的空格");
        check("a\nb\rc".equals(TextUtils.normalizeMultiline(" a\r\nb\rc ")), "仅归一化 CRLF");
        check("甲乙".equals(TextUtils.truncate("甲乙丙", 2)), "文本截断");
        check("&lt;&amp;&gt;&quot;&#39;".equals(HtmlUtils.escape("<&>\"'")), "网页转义");
        check("/app/chatForm.jsp".equals(UrlUtils.roomUrl("/app", Room.PUBLIC_NO)), "公共聊天室跳转");
        check("/chatForm.jsp?room=a%2Bb".equals(UrlUtils.roomUrl("", "a+b")), "房间号编码");
        check("/chatForm.jsp?room=public&jump=7".equals(UrlUtils.messageUrl("", Room.PUBLIC_NO, 7)),
                "公共消息定位链接");
    }

    private void customersAndPresence() throws Exception {
        app.customers().register("owner", "123456", "房主");
        try {
            app.customers().register("owner", "123456", "重复");
            throw new AssertionError("重复注册未被拒绝");
        } catch (ValidationException expected) {
            check(expected.getMessage().contains("已被注册"), "重复注册提示");
        }
        Customer owner = app.customers().authenticate("owner", "123456");
        Customer member = app.customers().authenticate("0002", "123456");
        app.presence().join("a", owner);
        app.presence().join("b", member);
        check(app.presence().getOnlineUsers().size() == 2, "在线人数");
        check(app.presence().getOnlineAccounts().contains("owner"), "在线账号");
        check(Room.PUBLIC_NO.equals(Room.normalizeRoomNo("  ")), "默认公共聊天室");
    }

    private void roomLifecycle() throws Exception {
        rooms.createRoom("a", ROOM, " 讨论组 ", " 简介 ");
        check(rooms.applyToJoin("b", ROOM).getOutcome() == ApplyOutcome.SUBMITTED, "提交申请");
        check(rooms.applyToJoin("b", ROOM).getOutcome() == ApplyOutcome.ALREADY_PENDING, "重复申请");
        check(rooms.listUserApplications("0002").get(0).getStatus() == RoomRequestStatus.PENDING, "申请状态");
        check("pending".equals(rooms.checkAccess(ROOM, "0002").getCode()), "审批前的访问提示");
        rooms.approveRequest("a", ROOM, "0002");
        check(rooms.checkAccess(ROOM, "0002").isAllowed(), "审批生效");
        rooms.updateRoom("a", ROOM, "讨论组", "简介", "公告");
        messages.post("a", ROOM, "原文", null);
        check(rooms.unreadCountsForRooms("0002", rooms.listUserRooms("0002"), Room.PUBLIC_NO)
                .get(ROOM) == 1, "通知不计入未读数");
        int id = messages.read(ROOM, "0002", null, null).getLatestId();
        check(rooms.unreadCountsForRooms("0002", rooms.listUserRooms("0002"), Room.PUBLIC_NO)
                .isEmpty(), "阅读后清空未读数");
        messages.setLike("b", ROOM, id, true);
        long version = messages.getLikeVersion(ROOM);
        messages.setLike("b", ROOM, id, true);
        check(messages.getLikeVersion(ROOM) == version, "重复点赞保持幂等");
        messages.post("b", ROOM, "回复", messages.quote(ROOM, "0002", id));
        messages.recallMessage("a", ROOM, id);
        check(messages.likes(ROOM, id, id).isEmpty(), "撤回清理点赞");
        List<ChatMessage> rows = messages.read(ROOM, "owner", null, null).getMessages();
        ChatMessage reply = rows.get(rows.size() - 1);
        check(reply.getQuote().isRecalled(), "撤回同步到引用");
        messages.deleteMessageForViewer("a", ROOM, reply.getId());
        check(hits("owner", "回复", SearchScope.ROOM) == 0, "个人删除隐藏搜索结果");
        check(hits("0002", "回复", SearchScope.ROOM) == 1, "个人删除不影响另一位成员");

        AttachmentService.Upload upload = app.attachments().start(ROOM, "文档.txt", 3);
        upload.append(0, 3, new ByteArrayInputStream(new byte[]{1, 2, 3}));
        messages.postAttachment("a", upload, "说明", null);
        int fileId = messages.read(ROOM, "0002", null, null).getLatestId();
        Attachment file = messages.attachment(fileId, "0002");
        Path path = app.attachments().path(file, false);
        check(Files.size(path) == 3 && hits("0002", "文档", SearchScope.ROOM) == 1, "附件上传和检索");
        AttachmentService.Upload failed = app.attachments().start(ROOM, "回滚.txt", 0);
        try {
            failed.complete(saved -> {
                check(Files.exists(app.attachments().path(saved, false)), "发布前附件已落盘");
                throw new SQLException("模拟数据库写入失败");
            });
            throw new AssertionError("未传递附件发布异常");
        } catch (SQLException expected) {
            check("模拟数据库写入失败".equals(expected.getMessage()), "附件发布异常透传");
            check(!Files.exists(path.resolveSibling(failed.getId())), "数据库写入失败时清理附件");
        }
        rooms.kickMember("a", ROOM, "0002");
        check("kicked".equals(rooms.checkAccess(ROOM, "0002").getCode()), "移出房间后的提示");
        rooms.dissolveRoom("a", ROOM);
        check(!Files.exists(path) && messages.attachment(fileId, "owner") == null, "注销清理附件");
        check(rooms.applyToJoin("b", ROOM).getOutcome() == ApplyOutcome.CLOSED, "已注销房间禁止申请");
    }

    private void directMessages() throws Exception {
        String dm = app.dms().openDm("a", "0002").getDmNo();
        check(app.dms().listUserDms("0002", Room.PUBLIC_NO).isEmpty(), "空会话不显示在对方列表");
        messages.post("a", dm, "私聊内容", null);
        check(app.dms().listUserDms("0002", Room.PUBLIC_NO).get(0).getUnreadCount() == 1, "私聊未读");
        check(hits("0002", "私聊内容", SearchScope.DM) == 1, "私聊搜索");
        check(hits("0002", "私聊内容", SearchScope.PUBLIC) == 0, "公共搜索范围");
        messages.read(dm, "0002", null, null);
        check(app.dms().listUserDms("0002", Room.PUBLIC_NO).get(0).getUnreadCount() == 0, "私聊已读");
    }

    private void concurrentPaging() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<?> first = pool.submit(() -> postBatch(start, "a"));
            Future<?> second = pool.submit(() -> postBatch(start, "b"));
            start.countDown();
            first.get();
            second.get();
        } finally {
            pool.shutdownNow();
        }
        MessagePage latest = messages.read(Room.PUBLIC_NO, "owner", null, null);
        check(latest.hasOlder() && latest.getMessages().size() == 20, "最新消息分页");
        int firstId = latest.getMessages().get(0).getId();
        MessagePage older = messages.read(Room.PUBLIC_NO, "owner", String.valueOf(firstId), null);
        check(!older.hasOlder() && older.getMessages().size() == 4, "历史分页不含临时通知");
        check(hits("owner", "并发消息", SearchScope.PUBLIC) == 24, "并发写入无遗漏");
        int lastId = latest.getLatestId();
        check(messages.read(Room.PUBLIC_NO, "owner", null, String.valueOf(lastId)).getMessages().isEmpty(),
                "最新游标轮询");
        check(messages.readAround(Room.PUBLIC_NO, "owner", firstId).hasNewer(), "搜索定位上下文");
    }

    private Void postBatch(CountDownLatch start, String session) throws Exception {
        start.await();
        for (int i = 0; i < 12; i++) {
            messages.post(session, Room.PUBLIC_NO, "并发消息" + session + i, null);
        }
        return null;
    }

    private void restart() throws Exception {
        check(app.presence().getOnlineUsers().isEmpty(), "在线状态不持久化");
        check(hits("owner", "并发消息", SearchScope.PUBLIC) == 24, "公共消息持久化");
        check(hits("owner", "私聊内容", SearchScope.DM) == 1, "私聊消息持久化");
        check("closed".equals(rooms.checkAccess(ROOM, "owner").getCode()), "注销状态持久化");
        Customer owner = app.customers().authenticate("owner", "123456");
        int previous = messages.read(Room.PUBLIC_NO, "owner", null, null).getLatestId();
        app.presence().join("new", owner);
        messages.post("new", Room.PUBLIC_NO, "重启后", null);
        MessagePage page = messages.read(Room.PUBLIC_NO, "owner", null, String.valueOf(previous));
        check(page.getLatestId() == previous + 2 && page.getMessages().get(0).isSystem(), "通知和消息编号连续");
    }

    private int hits(String viewer, String query, SearchScope scope) throws SQLException {
        return app.search().searchMessages(viewer, query, scope, null).getHits().size();
    }

    private static void check(boolean success, String description) {
        if (!success) throw new AssertionError(description);
    }
}
