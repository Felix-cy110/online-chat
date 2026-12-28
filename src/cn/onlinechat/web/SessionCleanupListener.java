package cn.onlinechat.web;

import cn.onlinechat.model.Customer;
import cn.onlinechat.service.ChatRoom;
import cn.onlinechat.service.AttachmentStore;
import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import javax.servlet.annotation.WebListener;
import javax.servlet.http.HttpSession;
import javax.servlet.http.HttpSessionEvent;
import javax.servlet.http.HttpSessionListener;

@WebListener
public class SessionCleanupListener implements HttpSessionListener {
    private static final ConcurrentMap<String, HttpSession> ACTIVE_SESSIONS = new ConcurrentHashMap<>();

    public static void invalidateQuietly(String sessionId) {
        if (sessionId == null) return;
        HttpSession session = ACTIVE_SESSIONS.remove(sessionId);
        if (session != null) {
            try {
                session.invalidate();
            } catch (IllegalStateException ignored) { }
        }
    }

    @Override
    public void sessionCreated(HttpSessionEvent event) {
        ACTIVE_SESSIONS.put(event.getSession().getId(), event.getSession());
    }

    @Override
    public void sessionDestroyed(HttpSessionEvent event) {
        ACTIVE_SESSIONS.remove(event.getSession().getId());
        AttachmentStore.Upload upload = (AttachmentStore.Upload) event.getSession().getAttribute(AttachmentServlet.PENDING);
        if (upload != null) {
            try {
                upload.cancel();
            } catch (IOException failure) {
                event.getSession().getServletContext().log("未能清理临时附件", failure);
            }
        }
        Customer customer = (Customer) event.getSession().getAttribute("customer");
        Object room = event.getSession().getServletContext().getAttribute(AppContextListener.CHAT_ROOM);
        if (customer != null && room instanceof ChatRoom) {
            ((ChatRoom) room).leave(event.getSession().getId());
        }
    }
}
