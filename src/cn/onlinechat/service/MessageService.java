package cn.onlinechat.service;

import cn.onlinechat.model.Attachment;
import cn.onlinechat.model.ChatMessage;
import cn.onlinechat.model.Customer;
import cn.onlinechat.model.MessagePage;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

public interface MessageService {
    void post(String sessionId, String rawRoomNo, String text, ChatMessage.Quote quote) throws SQLException;

    void postAttachment(String sessionId, AttachmentService.Upload upload, String caption,
                        ChatMessage.Quote quote) throws IOException, SQLException;

    Attachment attachment(int id, String account) throws SQLException;

    ChatMessage.Quote quote(String rawRoomNo, String account, int id) throws SQLException;

    void recallMessage(String sessionId, String rawRoomNo, int id) throws SQLException;

    void deleteMessageForViewer(String sessionId, String rawRoomNo, int id) throws SQLException;

    Map<Integer, Customer> recalls(String rawRoomNo, int first, int last) throws SQLException;

    void setLike(String sessionId, String rawRoomNo, int id, boolean liked) throws SQLException;

    long getLikeVersion(String rawRoomNo) throws SQLException;

    Map<Integer, List<Customer>> likes(String rawRoomNo, int first, int last) throws SQLException;

    MessagePage read(String rawRoomNo, String account, String before, String after) throws SQLException;

    MessagePage readAround(String rawRoomNo, String account, int targetId) throws SQLException;
}
