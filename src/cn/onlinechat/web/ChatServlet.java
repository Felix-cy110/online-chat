package cn.onlinechat.web;

import cn.onlinechat.config.ChatConfig;
import cn.onlinechat.exception.RoomAccessException;
import cn.onlinechat.model.ChatMessage;
import cn.onlinechat.model.Customer;
import cn.onlinechat.model.Room;
import cn.onlinechat.utils.TextUtils;
import cn.onlinechat.utils.UrlUtils;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import java.io.IOException;
import java.sql.SQLException;

@WebServlet("/chatAction")
public class ChatServlet extends BaseServlet {
    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        request.setCharacterEncoding("UTF-8");
        HttpSession session = request.getSession(false);
        String sessionId = session.getId();
        Customer viewer = (Customer) session.getAttribute("customer");
        String action = request.getParameter("action");
        String roomNo = Room.normalizeRoomNo(request.getParameter("room"));
        String homeUrl = request.getContextPath() + "/chatForm.jsp";
        if ("like".equals(action)) {
            String liked = request.getParameter("liked");
            try {
                if (!"true".equals(liked) && !"false".equals(liked)) throw new IllegalArgumentException();
                services.messages().setLike(sessionId, roomNo, Integer.parseInt(request.getParameter("id")), Boolean.parseBoolean(liked));
                response.setStatus(HttpServletResponse.SC_NO_CONTENT);
            } catch (RoomAccessException denied) {
                session.setAttribute("roomNotice", denied.getMessage());
                response.setHeader("X-Room-Redirect", homeUrl);
                response.sendError(denied.getAccess().getHttpStatus());
            } catch (IllegalArgumentException invalid) {
                sendTextError(response, HttpServletResponse.SC_BAD_REQUEST, invalid.getMessage());
            } catch (SQLException failure) {
                getServletContext().log("点赞保存失败", failure);
                response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            }
            return;
        }
        if ("recall".equals(action)) {
            try {
                services.messages().recallMessage(sessionId, roomNo, Integer.parseInt(request.getParameter("id")));
                response.setStatus(HttpServletResponse.SC_NO_CONTENT);
            } catch (RoomAccessException denied) {
                session.setAttribute("roomNotice", denied.getMessage());
                response.setHeader("X-Room-Redirect", homeUrl);
                sendTextError(response, denied.getAccess().getHttpStatus(), denied.getMessage());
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
                services.messages().deleteMessageForViewer(sessionId, roomNo, Integer.parseInt(request.getParameter("id")));
                response.setStatus(HttpServletResponse.SC_NO_CONTENT);
            } catch (RoomAccessException denied) {
                session.setAttribute("roomNotice", denied.getMessage());
                response.setHeader("X-Room-Redirect", homeUrl);
                sendTextError(response, denied.getAccess().getHttpStatus(), denied.getMessage());
            } catch (IllegalArgumentException invalid) {
                sendTextError(response, HttpServletResponse.SC_BAD_REQUEST, invalid.getMessage());
            } catch (SQLException failure) {
                getServletContext().log("删除消息失败", failure);
                sendTextError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "删除失败，请稍后重试。");
            }
            return;
        }
        String text = TextUtils.normalizeMultiline(request.getParameter("msg"));
        if (!text.isEmpty()) {
            text = TextUtils.truncate(text, ChatConfig.MAX_MESSAGE_LENGTH);
            try {
                String target = request.getParameter("replyTo");
                ChatMessage.Quote quote = target == null || target.isEmpty()
                        ? null : services.messages().quote(roomNo, viewer.getAccount(), Integer.parseInt(target));
                request.setAttribute("quote", quote);
                services.messages().post(sessionId, roomNo, text, quote);
                if ("text".equals(action)) {
                    response.setStatus(HttpServletResponse.SC_NO_CONTENT);
                    return;
                }
            } catch (RoomAccessException denied) {
                session.setAttribute("roomNotice", denied.getMessage());
                if ("text".equals(action)) {
                    response.setHeader("X-Room-Redirect", homeUrl);
                    response.sendError(denied.getAccess().getHttpStatus());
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
                request.getRequestDispatcher(UrlUtils.roomUrl("", roomNo)).forward(request, response);
                return;
            }
        }
        response.sendRedirect(UrlUtils.roomUrl(request.getContextPath(), roomNo));
    }
}
