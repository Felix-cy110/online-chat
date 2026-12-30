package cn.onlinechat.config;

import cn.onlinechat.dao.AvatarDao;
import cn.onlinechat.dao.CustomerDao;
import cn.onlinechat.dao.DmDao;
import cn.onlinechat.dao.MessageDao;
import cn.onlinechat.dao.RoomDao;
import cn.onlinechat.service.AttachmentService;
import cn.onlinechat.service.AvatarService;
import cn.onlinechat.service.CustomerService;
import cn.onlinechat.service.DmService;
import cn.onlinechat.service.MessageService;
import cn.onlinechat.service.PresenceService;
import cn.onlinechat.service.RoomService;
import cn.onlinechat.service.SearchService;
import cn.onlinechat.service.impl.AttachmentServiceImpl;
import cn.onlinechat.service.impl.AvatarServiceImpl;
import cn.onlinechat.service.impl.ChatState;
import cn.onlinechat.service.impl.CustomerServiceImpl;
import cn.onlinechat.service.impl.DmServiceImpl;
import cn.onlinechat.service.impl.MessageServiceImpl;
import cn.onlinechat.service.impl.PresenceServiceImpl;
import cn.onlinechat.service.impl.RoomServiceImpl;
import cn.onlinechat.service.impl.SearchServiceImpl;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.SQLException;

/** 一个 Web 应用实例只装配一次，所有请求复用同一组服务和聊天状态。 */
public final class ApplicationConfig {
    private final CustomerService customers;
    private final PresenceService presence;
    private final RoomService rooms;
    private final DmService dms;
    private final MessageService messages;
    private final SearchService search;
    private final AttachmentService attachments;
    private final AvatarService avatars;

    /** 数据库和上传文件共用此目录。部署时可通过系统属性 onlinechat.dataDir 指定持久化位置。 */
    public static Path dataDirectory() {
        return Paths.get(System.getProperty("onlinechat.dataDir",
                Paths.get(System.getProperty("user.home"), ".online-chat").toString()));
    }

    public ApplicationConfig(Path directory, String seed, String contextPath)
            throws IOException, SQLException, ClassNotFoundException {
        String jdbcUrl = new DatabaseInitializer().initialize(directory, seed);
        Path uploads = directory.resolve("uploads");
        attachments = new AttachmentServiceImpl(uploads);
        avatars = new AvatarServiceImpl(uploads.resolve("avatars"), new AvatarDao(jdbcUrl), contextPath);

        CustomerDao customerDao = new CustomerDao(jdbcUrl);
        customerDao.purgeExpiredTokens();
        RoomDao roomDao = new RoomDao(jdbcUrl);
        DmDao dmDao = new DmDao(jdbcUrl);
        MessageDao messageDao = new MessageDao(jdbcUrl);
        // 临时通知与持久消息共用递增编号，所有会写入这两类消息的服务必须共用同一个状态对象。
        ChatState state = new ChatState(messageDao);

        customers = new CustomerServiceImpl(customerDao);
        presence = new PresenceServiceImpl(state, roomDao);
        dms = new DmServiceImpl(state, presence, dmDao);
        rooms = new RoomServiceImpl(state, presence, roomDao, dmDao, attachments);
        messages = new MessageServiceImpl(state, presence, rooms, messageDao, roomDao, dmDao, attachments);
        search = new SearchServiceImpl(roomDao, dmDao, messageDao);
    }

    public CustomerService customers() { return customers; }
    public PresenceService presence() { return presence; }
    public RoomService rooms() { return rooms; }
    public DmService dms() { return dms; }
    public MessageService messages() { return messages; }
    public SearchService search() { return search; }
    public AttachmentService attachments() { return attachments; }
    public AvatarService avatars() { return avatars; }
}
