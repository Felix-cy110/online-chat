package cn.onlinechat.web;

import cn.onlinechat.service.ChatRoom;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;

@WebServlet("/logoutAction")
public class LogoutServlet extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        HttpSession session = request.getSession(false);
        if (session != null) {
            ((ChatRoom) getServletContext().getAttribute(AppContextListener.CHAT_ROOM)).leave(session.getId());
            session.invalidate();
        }
        response.sendRedirect(request.getContextPath() + "/loginForm.jsp");
    }
}
