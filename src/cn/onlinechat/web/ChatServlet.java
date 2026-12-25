package cn.onlinechat.web;

import cn.onlinechat.model.ChatMessage;
import cn.onlinechat.model.Customer;
import cn.onlinechat.model.Room;
import cn.onlinechat.service.AttachmentStore;
import cn.onlinechat.service.ChatRoom;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.net.URLEncoder;
import java.sql.SQLException;

@WebServlet("/chatAction")
public class ChatServlet extends HttpServlet {
    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        request.setCharacterEncoding("UTF-8");
        ChatRoom room = (ChatRoom) getServletContext().getAttribute(AppContextListener.CHAT_ROOM);
        HttpSession session = request.getSession(false);
        String sessionId = session.getId();
        Customer viewer = (Customer) session.getAttribute("customer");
        String action = request.getParameter("action");
        String roomNo = ChatRoom.normalizeRoomNo(request.getParameter("room"));
        String homeUrl = request.getContextPath() + "/chatForm.jsp";
        if ("like".equals(action)) {
            String liked = request.getParameter("liked");
            try {
                if (!"true".equals(liked) && !"false".equals(liked)) throw new IllegalArgumentException();
                room.setLike(sessionId, roomNo, Integer.parseInt(request.getParameter("id")), Boolean.parseBoolean(liked));
                response.setStatus(HttpServletResponse.SC_NO_CONTENT);
            } catch (ChatRoom.RoomAccessException denied) {
                session.setAttribute("roomNotice", denied.access.message);
                response.setHeader("X-Room-Redirect", homeUrl);
                response.sendError(denied.access.httpStatus);
            } catch (IllegalArgumentException invalid) {
                sendTextError(response, HttpServletResponse.SC_BAD_REQUEST, invalid.getMessage());
            } catch (SQLException failure) {
                getServletContext().log("点赞保存失败", failure);
                response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            }
            return;
        }
        if ("recall".equals(action)) {
            AttachmentStore store = (AttachmentStore) getServletContext().getAttribute(AppContextListener.ATTACHMENT_STORE);
            try {
                room.recallMessage(sessionId, roomNo, Integer.parseInt(request.getParameter("id")), store);
                response.setStatus(HttpServletResponse.SC_NO_CONTENT);
            } catch (ChatRoom.RoomAccessException denied) {
                session.setAttribute("roomNotice", denied.access.message);
                response.setHeader("X-Room-Redirect", homeUrl);
                sendTextError(response, denied.access.httpStatus, denied.access.message);
            } catch (SecurityException forbidden) {
                sendTextError(response, HttpServletResponse.SC_FORBIDDEN, forbidden.getMessage());
            } catch (IllegalArgumentException invalid) {
                sendTextError(response, HttpServletResponse.SC_BAD_REQUEST, invalid.getMessage());
            } catch (SQLException failure) {
                getServletContext().log("撤回消息失败", failure);
                sendTextError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "撤回失败，请稍后重试。");
            }
            return;
        }
        if ("delete".equals(action)) {
            try {
                room.deleteMessageForViewer(sessionId, roomNo, Integer.parseInt(request.getParameter("id")));
                response.setStatus(HttpServletResponse.SC_NO_CONTENT);
            } catch (ChatRoom.RoomAccessException denied) {
                session.setAttribute("roomNotice", denied.access.message);
                response.setHeader("X-Room-Redirect", homeUrl);
                sendTextError(response, denied.access.httpStatus, denied.access.message);
            } catch (IllegalArgumentException invalid) {
                sendTextError(response, HttpServletResponse.SC_BAD_REQUEST, invalid.getMessage());
            } catch (SQLException failure) {
                getServletContext().log("删除消息失败", failure);
                sendTextError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "删除失败，请稍后重试。");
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
                            ? null : room.quote(roomNo, viewer.getAccount(), Integer.parseInt(target));
                    request.setAttribute("quote", quote);
                    room.post(sessionId, roomNo, text, quote, null);
                    if ("text".equals(action)) {
                        response.setStatus(HttpServletResponse.SC_NO_CONTENT);
                        return;
                    }
                } catch (ChatRoom.RoomAccessException denied) {
                    session.setAttribute("roomNotice", denied.access.message);
                    if ("text".equals(action)) {
                        response.setHeader("X-Room-Redirect", homeUrl);
                        response.sendError(denied.access.httpStatus);
                    } else {
                        response.sendRedirect(homeUrl);
                    }
                    return;
                } catch (IllegalArgumentException invalid) {
                    request.setAttribute("error", "找不到要回复的消息，请重新选择。");
                } catch (SQLException failure) {
                    getServletContext().log("消息保存失败", failure);
                    request.setAttribute("error", "消息未能保存，已保留输入内容，请重试。");
                }
                if (request.getAttribute("error") != null) {
                    request.setAttribute("draft", text);
                    String forwardUrl = Room.PUBLIC_NO.equals(roomNo)
                            ? "/chatForm.jsp"
                            : "/chatForm.jsp?room=" + URLEncoder.encode(roomNo, "UTF-8");
                    request.getRequestDispatcher(forwardUrl).forward(request, response);
                    return;
                }
            }
        }
        response.sendRedirect(Room.PUBLIC_NO.equals(roomNo)
                ? homeUrl
                : homeUrl + "?room=" + URLEncoder.encode(roomNo, "UTF-8"));
    }

    private void sendTextError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("text/plain;charset=UTF-8");
        response.getWriter().write(message == null ? "" : message);
    }
}
