package cn.onlinechat.web;

import cn.onlinechat.model.Customer;
import cn.onlinechat.service.ChatRoom;
import cn.onlinechat.service.AttachmentStore;
import java.io.IOException;
import javax.servlet.annotation.WebListener;
import javax.servlet.http.HttpSessionEvent;
import javax.servlet.http.HttpSessionListener;

@WebListener
public class SessionCleanupListener implements HttpSessionListener {
    @Override public void sessionCreated(HttpSessionEvent event) { }

    @Override
    public void sessionDestroyed(HttpSessionEvent event) {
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
