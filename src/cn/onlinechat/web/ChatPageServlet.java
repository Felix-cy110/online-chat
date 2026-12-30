package cn.onlinechat.web;

import cn.onlinechat.model.AccessResult;
import cn.onlinechat.model.Customer;
import cn.onlinechat.model.Room;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Set;
import java.util.UUID;

@WebServlet("/chatForm.jsp")
public class ChatPageServlet extends BaseServlet {
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        response.setContentType("text/html;charset=UTF-8");
        HttpSession session = request.getSession();
        Customer customer = (Customer) session.getAttribute("customer");
        if (customer == null) {
            response.sendRedirect(request.getContextPath() + "/loginForm.jsp");
            return;
        }
        String account = customer.getAccount();
        String roomNo = Room.normalizeRoomNo(request.getParameter("room"));
        try {
            AccessResult access = services.rooms().checkAccess(roomNo, account);
            if (!access.isAllowed()) {
                session.setAttribute("roomNotice", access.getMessage());
                response.sendRedirect(request.getContextPath() + "/chatForm.jsp");
                return;
            }
            Set<String> onlineAccounts = services.presence().getOnlineAccounts();
            session.setAttribute("activeRoom", roomNo);
            if (session.getAttribute("roomToken") == null) {
                session.setAttribute("roomToken", UUID.randomUUID().toString());
            }
            String notice = (String) session.getAttribute("roomNotice");
            if (notice != null) {
                session.removeAttribute("roomNotice");
                if (request.getAttribute("error") == null && request.getAttribute("notice") == null) {
                    request.setAttribute("notice", notice);
                }
            }
            Room room = access.getRoom();
            request.setAttribute("currentRoomObj", room);
            request.setAttribute("peerOnline", room.isDm() && onlineAccounts.contains(room.getPeerAccount()));
            RoomSidebar.prepare(request, services, account, roomNo, onlineAccounts);
            request.getRequestDispatcher("/WEB-INF/chatForm.jsp").forward(request, response);
        } catch (SQLException failure) {
            throw new ServletException("无法读取聊天室", failure);
        }
    }

    // 消息发送失败时，聊天表单会通过 POST 转发回来以保留草稿和引用。
    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        doGet(request, response);
    }
}
