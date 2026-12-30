package cn.onlinechat.web;

import cn.onlinechat.model.AccessResult;
import cn.onlinechat.model.Customer;
import cn.onlinechat.model.MessagePage;
import cn.onlinechat.model.Room;
import cn.onlinechat.service.MessageService;
import cn.onlinechat.service.RoomService;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

@WebServlet("/msgs.jsp")
public class MessageViewServlet extends BaseServlet {
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        response.setContentType("text/html;charset=UTF-8");
        response.setHeader("Cache-Control", "no-store, no-cache, must-revalidate");
        HttpSession session = request.getSession(false);
        Customer viewer = (Customer) session.getAttribute("customer");
        String view = request.getParameter("view");
        String before = request.getParameter("before");
        String after = request.getParameter("after");
        boolean fragment = !"users".equals(view) && (before != null || after != null);
        request.setAttribute("fragment", fragment);
        try {
            if ("dmUsers".equals(view)) {
                prepareDmUsers(request, viewer.getAccount());
            } else if (!prepareRoomView(request, response, viewer.getAccount(), view, fragment)) {
                return;
            }
            request.getRequestDispatcher("/WEB-INF/msgs.jsp").forward(request, response);
        } catch (SQLException failure) {
            throw new ServletException("无法读取聊天信息", failure);
        }
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        doGet(request, response);
    }

    private boolean prepareRoomView(HttpServletRequest request, HttpServletResponse response,
                                    String account, String view, boolean fragment) throws SQLException, IOException {
        String roomNo = Room.normalizeRoomNo(request.getParameter("room"));
        // 成员、点赞和撤回查询共用此处的访问检查，进入各视图分支前先确认查看者有权访问。
        AccessResult access = services.rooms().checkAccess(roomNo, account);
        if (!access.isAllowed()) {
            String homeUrl = request.getContextPath() + "/chatForm.jsp";
            request.getSession().setAttribute("roomNotice", access.getMessage());
            if ("members".equals(view) || "likes".equals(view) || fragment) {
                response.setHeader("X-Room-Redirect", homeUrl);
                sendViewError(response, access.getHttpStatus(), null);
                return false;
            }
            request.setAttribute("homeUrl", homeUrl);
            return true;
        }

        Room room = access.getRoom();
        request.setAttribute("currentRoom", roomNo);
        request.setAttribute("currentRoomObj", room);
        if ("members".equals(view)) {
            request.setAttribute("members", room.isPublic()
                    ? services.customers().listMembers() : services.rooms().getRoomMembers(roomNo));
        } else if ("likes".equals(view)) {
            if (!prepareLikes(request, roomNo)) {
                sendViewError(response, HttpServletResponse.SC_BAD_REQUEST, null);
                return false;
            }
        } else if ("users".equals(view)) {
            response.setHeader("Refresh", "10");
            prepareUsers(request, roomNo, room, account);
        } else {
            // 仅首次定位搜索结果时使用 jump，后续翻页和轮询继续沿用各自的游标。
            Integer jumpId = fragment ? null : parseJump(request.getParameter("jump"));
            MessagePage page;
            try {
                page = jumpId != null
                        ? services.messages().readAround(roomNo, account, jumpId)
                        : services.messages().read(roomNo, account, request.getParameter("before"), request.getParameter("after"));
            } catch (IllegalArgumentException invalidCursor) {
                sendViewError(response, HttpServletResponse.SC_BAD_REQUEST, "无效的消息游标");
                return false;
            }
            request.setAttribute("jumpId", jumpId);
            request.setAttribute("batch", page);
            request.setAttribute("likeVersion", services.messages().getLikeVersion(roomNo));
        }
        return true;
    }

    private void prepareDmUsers(HttpServletRequest request, String viewer) throws SQLException {
        List<Customer> all = services.customers().listMembers();
        Set<String> online = services.presence().getOnlineAccounts();
        List<Customer> ordered = new ArrayList<>();
        List<Customer> offline = new ArrayList<>();
        for (Customer member : all) {
            if (viewer.equals(member.getAccount())) continue;
            if (online.contains(member.getAccount())) ordered.add(member);
            else offline.add(member);
        }
        ordered.addAll(offline);
        request.setAttribute("dmUsers", ordered);
        request.setAttribute("onlineAccounts", online);
    }

    private void prepareUsers(HttpServletRequest request, String roomNo, Room room, String viewer) throws SQLException {
        if (room.isDm()) {
            request.setAttribute("peerProfile", services.customers().profile(room.getPeerAccount()));
            request.setAttribute("peerOnline", services.presence().isAccountOnline(room.getPeerAccount()));
        } else if (room.isPublic()) {
            request.setAttribute("users", services.presence().getOnlineUsers());
        } else {
            RoomService rooms = services.rooms();
            request.setAttribute("pending", room.isOwner(viewer)
                    ? rooms.listPendingRequestsForRoom(roomNo, viewer) : Collections.emptyList());
            request.setAttribute("onlineMembers", rooms.getOnlineRoomMembers(roomNo));
            request.setAttribute("offlineMembers", rooms.getOfflineRoomMembers(roomNo));
        }
    }

    private boolean prepareLikes(HttpServletRequest request, String roomNo) throws SQLException {
        int first;
        int last;
        try {
            first = Integer.parseInt(request.getParameter("first"));
            last = Integer.parseInt(request.getParameter("last"));
        } catch (NumberFormatException invalid) {
            return false;
        }
        if (first <= 0 || first > last) return false;
        MessageService messages = services.messages();
        request.setAttribute("likeVersion", messages.getLikeVersion(roomNo));
        request.setAttribute("likes", messages.likes(roomNo, first, last));
        request.setAttribute("recalls", messages.recalls(roomNo, first, last));
        return true;
    }

    private void sendViewError(HttpServletResponse response, int status, String message) throws IOException {
        // 与原 JSP 一样先确定响应字符集，避免容器重写错误页的编码声明。
        response.getWriter();
        response.sendError(status, message);
    }

    private Integer parseJump(String jump) {
        if (jump == null || jump.trim().isEmpty()) return null;
        try {
            int id = Integer.parseInt(jump.trim());
            return id > 0 ? id : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
