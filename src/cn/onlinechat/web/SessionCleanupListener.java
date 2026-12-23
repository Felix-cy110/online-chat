package cn.onlinechat.web;

import cn.onlinechat.model.Customer;
import cn.onlinechat.service.ChatRoom;
import javax.servlet.annotation.WebListener;
import javax.servlet.http.HttpSessionEvent;
import javax.servlet.http.HttpSessionListener;

@WebListener
public class SessionCleanupListener implements HttpSessionListener {
    @Override public void sessionCreated(HttpSessionEvent event) { }

    @Override
    public void sessionDestroyed(HttpSessionEvent event) {
        Customer customer = (Customer) event.getSession().getAttribute("customer");
        Object room = event.getSession().getServletContext().getAttribute(AppContextListener.CHAT_ROOM);
        if (customer != null && room instanceof ChatRoom) {
            ((ChatRoom) room).leave(event.getSession().getId());
        }
    }
}
