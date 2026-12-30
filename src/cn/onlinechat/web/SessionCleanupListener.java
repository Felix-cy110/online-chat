package cn.onlinechat.web;

import cn.onlinechat.config.ApplicationConfig;
import cn.onlinechat.model.Customer;
import cn.onlinechat.service.AttachmentService;

import javax.servlet.annotation.WebListener;
import javax.servlet.http.HttpSession;
import javax.servlet.http.HttpSessionEvent;
import javax.servlet.http.HttpSessionListener;

import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/** 跟踪容器会话，供重新登录时注销旧会话，并在会话销毁时回收未完成的上传任务。 */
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
        AttachmentService.Upload upload = (AttachmentService.Upload) event.getSession().getAttribute(AttachmentServlet.PENDING);
        if (upload != null) {
            try {
                upload.cancel();
            } catch (IOException failure) {
                event.getSession().getServletContext().log("未能清理临时附件", failure);
            }
        }
        Customer customer = (Customer) event.getSession().getAttribute("customer");
        ApplicationConfig services = AppContextListener.services(event.getSession().getServletContext());
        if (customer != null && services != null) {
            // 同一账号可能已有新会话或通过凭证恢复了其他会话，这里只解除被销毁的这一条绑定。
            services.presence().leave(event.getSession().getId());
        }
    }
}
