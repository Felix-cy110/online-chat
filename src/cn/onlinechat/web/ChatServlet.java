package cn.onlinechat.web;

import cn.onlinechat.service.ChatRoom;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

@WebServlet("/chatAction")
public class ChatServlet extends HttpServlet {
    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        request.setCharacterEncoding("UTF-8");
        String text = request.getParameter("msg");
        if (text != null) {
            text = text.trim();
            if (!text.isEmpty()) {
                if (text.length() > 500) text = text.substring(0, 500);
                ((ChatRoom) getServletContext().getAttribute(AppContextListener.CHAT_ROOM)).post(
                        request.getSession(false).getId(), text);
            }
        }
        response.sendRedirect(request.getContextPath() + "/chatForm.jsp");
    }
}
