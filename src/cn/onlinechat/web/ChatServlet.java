package cn.onlinechat.web;

import cn.onlinechat.model.ChatMessage;
import cn.onlinechat.service.ChatRoom;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;

@WebServlet("/chatAction")
public class ChatServlet extends HttpServlet {
    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        request.setCharacterEncoding("UTF-8");
        ChatRoom room = (ChatRoom) getServletContext().getAttribute(AppContextListener.CHAT_ROOM);
        String sessionId = request.getSession(false).getId();
        if ("like".equals(request.getParameter("action"))) {
            String liked = request.getParameter("liked");
            try {
                if (!"true".equals(liked) && !"false".equals(liked)) throw new IllegalArgumentException();
                room.setLike(sessionId, Integer.parseInt(request.getParameter("id")), Boolean.parseBoolean(liked));
                response.setStatus(HttpServletResponse.SC_NO_CONTENT);
            } catch (IllegalArgumentException invalid) {
                response.sendError(HttpServletResponse.SC_BAD_REQUEST);
            } catch (SQLException failure) {
                getServletContext().log("点赞保存失败", failure);
                response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            }
            return;
        }
        String text = request.getParameter("msg");
        if (text != null) {
            text = text.replace("\r\n", "\n").trim();
            if (!text.isEmpty()) {
                if (text.length() > 500) text = text.substring(0, 500);
                try {
                    String target = request.getParameter("replyTo");
                    ChatMessage.Quote quote = target == null || target.isEmpty()
                            ? null : room.quote(Integer.parseInt(target));
                    request.setAttribute("quote", quote);
                    room.post(sessionId, text, quote, null);
                    if ("text".equals(request.getParameter("action"))) {
                        response.setStatus(HttpServletResponse.SC_NO_CONTENT);
                        return;
                    }
                } catch (IllegalArgumentException invalid) {
                    request.setAttribute("error", "找不到要回复的消息，请重新选择。");
                } catch (SQLException failure) {
                    getServletContext().log("消息保存失败", failure);
                    request.setAttribute("error", "消息未能保存，已保留输入内容，请重试。");
                }
                if (request.getAttribute("error") != null) {
                    request.setAttribute("draft", text);
                    request.getRequestDispatcher("/chatForm.jsp").forward(request, response);
                    return;
                }
            }
        }
        response.sendRedirect(request.getContextPath() + "/chatForm.jsp");
    }
}
