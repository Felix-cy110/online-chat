package cn.onlinechat.web;

import cn.onlinechat.dao.RoomDao;
import cn.onlinechat.model.Customer;
import cn.onlinechat.model.DmConversation;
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
import java.util.List;

@WebServlet(urlPatterns = {"/roomAction", "/roomsSidebar"})
public class RoomServlet extends HttpServlet {
    private ChatRoom chatRoom;
    private AttachmentStore store;

    @Override
    public void init() {
        chatRoom = (ChatRoom) getServletContext().getAttribute(AppContextListener.CHAT_ROOM);
        store = (AttachmentStore) getServletContext().getAttribute(AppContextListener.ATTACHMENT_STORE);
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        response.setHeader("Cache-Control", "no-store, no-cache, must-revalidate");
        if (!"/roomsSidebar".equals(request.getServletPath())) {
            response.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
            return;
        }
        Customer viewer = (Customer) request.getSession(false).getAttribute("customer");
        String currentRoom = ChatRoom.normalizeRoomNo(request.getParameter("current"));
        try {
            ChatRoom.AccessResult access = chatRoom.checkAccess(currentRoom, viewer.getAccount());
            if (access.allowed) {
                request.setAttribute("currentRoomObj", access.room);
            }
            request.setAttribute("currentRoom", currentRoom);
            request.setAttribute("myDms", chatRoom.listUserDms(viewer.getAccount(), currentRoom));
            request.setAttribute("onlineAccounts", chatRoom.getOnlineAccounts());
            List<Room> myRooms = chatRoom.listUserRooms(viewer.getAccount());
            request.setAttribute("myRooms", myRooms);
            request.setAttribute("roomUnreadCounts", chatRoom.unreadCountsForRooms(viewer.getAccount(), myRooms, currentRoom));
            request.setAttribute("pendingCounts", chatRoom.pendingRequestCountsForOwner(viewer.getAccount()));
            request.setAttribute("myApplications", chatRoom.listUserApplications(viewer.getAccount()));
            request.getRequestDispatcher("/WEB-INF/roomsSidebar.jsp").forward(request, response);
        } catch (SQLException failure) {
            throw new ServletException("无法读取房间列表", failure);
        }
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        response.setHeader("Cache-Control", "no-store");
        if (!"/roomAction".equals(request.getServletPath())) {
            response.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
            return;
        }
        request.setCharacterEncoding("UTF-8");
        HttpSession session = request.getSession(false);
        String expectedToken = (String) session.getAttribute("roomToken");
        if (expectedToken == null || !expectedToken.equals(value(request.getParameter("token")))) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        boolean ajax = "1".equals(request.getHeader("X-Chat-Action"));
        String action = value(request.getParameter("action"));
        String currentRoom = ChatRoom.normalizeRoomNo(request.getParameter("currentRoom"));
        String roomNo = value(request.getParameter("roomNo")).trim();
        if (roomNo.isEmpty()) roomNo = value(request.getParameter("room")).trim();
        String targetAccount = value(request.getParameter("account")).trim();
        String contextPath = request.getContextPath();
        String fallbackUrl = roomUrl(contextPath, currentRoom);

        try {
            if ("openDm".equals(action)) {
                DmConversation dm = chatRoom.openDm(session.getId(), targetAccount);
                String target = roomUrl(contextPath, dm.dmNo);
                if (ajax) {
                    response.setHeader("X-Room-Redirect", target);
                    response.setStatus(HttpServletResponse.SC_NO_CONTENT);
                } else {
                    response.sendRedirect(target);
                }
                return;
            }
            if ("create".equals(action)) {
                Room created = chatRoom.createRoom(session.getId(), roomNo,
                        request.getParameter("name"), request.getParameter("description"));
                session.setAttribute("roomNotice", "已创建房间「" + created.name + "」，房间号：" + created.roomNo);
                String target = roomUrl(contextPath, created.roomNo);
                if (ajax) {
                    response.setHeader("X-Room-Redirect", target);
                    response.setStatus(HttpServletResponse.SC_NO_CONTENT);
                } else {
                    response.sendRedirect(target);
                }
                return;
            }
            if ("update".equals(action)) {
                Room updated = chatRoom.updateRoom(session.getId(), roomNo,
                        request.getParameter("name"),
                        request.getParameter("description"),
                        request.getParameter("announcement"));
                if (ajax) {
                    response.setStatus(HttpServletResponse.SC_NO_CONTENT);
                } else {
                    session.setAttribute("roomNotice", "房间信息已保存。");
                    String rawCurrent = value(request.getParameter("currentRoom")).trim();
                    response.sendRedirect(roomUrl(contextPath, rawCurrent.isEmpty() ? updated.roomNo : currentRoom));
                }
                return;
            }
            if ("apply".equals(action)) {
                RoomDao.ApplyResult result = chatRoom.applyToJoin(session.getId(), roomNo);
                String redirectTarget = fallbackUrl;
                switch (result.outcome) {
                    case SUBMITTED:
                        session.setAttribute("roomNotice", "已提交加入房间「" + result.room.name + "」的申请，请等待房主同意。");
                        break;
                    case ALREADY_MEMBER:
                        session.setAttribute("roomNotice", "您已经是房间「" + result.room.name + "」的成员。");
                        redirectTarget = roomUrl(contextPath, result.room.roomNo);
                        break;
                    case ALREADY_PENDING:
                        session.setAttribute("roomNotice", "您已提交过加入房间「" + result.room.name + "」的申请，请等待房主审批。");
                        break;
                    case NOT_FOUND:
                        session.setAttribute("roomNotice", "未找到房间号「" + roomNo + "」，请核对后重试。");
                        break;
                    case CLOSED:
                        session.setAttribute("roomNotice", "房间「" + result.room.name + "」已被房主注销，无法加入。");
                        break;
                }
                if (ajax) {
                    response.setHeader("X-Room-Redirect", redirectTarget);
                    response.setStatus(HttpServletResponse.SC_NO_CONTENT);
                } else {
                    response.sendRedirect(redirectTarget);
                }
                return;
            }
            if ("cancelApply".equals(action)) {
                chatRoom.cancelOrDismissRequest(session.getId(), roomNo);
                finishSimple(response, ajax, fallbackUrl);
                return;
            }
            if ("approve".equals(action)) {
                if (targetAccount.isEmpty()) throw new IllegalArgumentException("缺少成员账号。");
                chatRoom.approveRequest(session.getId(), roomNo, targetAccount);
                finishSimple(response, ajax, roomUrl(contextPath, roomNo));
                return;
            }
            if ("reject".equals(action)) {
                if (targetAccount.isEmpty()) throw new IllegalArgumentException("缺少成员账号。");
                chatRoom.rejectRequest(session.getId(), roomNo, targetAccount);
                finishSimple(response, ajax, roomUrl(contextPath, roomNo));
                return;
            }
            if ("kick".equals(action)) {
                if (targetAccount.isEmpty()) throw new IllegalArgumentException("缺少成员账号。");
                chatRoom.kickMember(session.getId(), roomNo, targetAccount);
                finishSimple(response, ajax, roomUrl(contextPath, roomNo));
                return;
            }
            if ("leave".equals(action)) {
                chatRoom.leaveRoom(session.getId(), roomNo);
                session.setAttribute("roomNotice", "已退出房间。");
                String home = contextPath + "/chatForm.jsp";
                if (ajax) {
                    response.setHeader("X-Room-Redirect", home);
                    response.setStatus(HttpServletResponse.SC_NO_CONTENT);
                } else {
                    response.sendRedirect(home);
                }
                return;
            }
            if ("dissolve".equals(action)) {
                Room dissolved = chatRoom.dissolveRoom(session.getId(), roomNo, store);
                session.setAttribute("roomNotice", "已注销房间「" + dissolved.name + "」。");
                String home = contextPath + "/chatForm.jsp";
                if (ajax) {
                    response.setHeader("X-Room-Redirect", home);
                    response.setStatus(HttpServletResponse.SC_NO_CONTENT);
                } else {
                    response.sendRedirect(home);
                }
                return;
            }
            throw new IllegalArgumentException("不支持的操作。");
        } catch (ChatRoom.RoomAccessException denied) {
            session.setAttribute("roomNotice", denied.access.message);
            String home = contextPath + "/chatForm.jsp";
            if (ajax) {
                response.setHeader("X-Room-Redirect", home);
                sendTextError(response, denied.access.httpStatus, denied.access.message);
            } else {
                response.sendRedirect(home);
            }
        } catch (IllegalArgumentException invalid) {
            if (ajax) {
                sendTextError(response, HttpServletResponse.SC_BAD_REQUEST, invalid.getMessage());
            } else {
                session.setAttribute("roomNotice", invalid.getMessage());
                response.sendRedirect(fallbackUrl);
            }
        } catch (SQLException failure) {
            getServletContext().log("房间操作失败", failure);
            if (ajax) {
                sendTextError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "操作失败，请稍后重试。");
            } else {
                session.setAttribute("roomNotice", "操作失败，请稍后重试。");
                response.sendRedirect(fallbackUrl);
            }
        }
    }

    private void finishSimple(HttpServletResponse response, boolean ajax, String redirectUrl) throws IOException {
        if (ajax) response.setStatus(HttpServletResponse.SC_NO_CONTENT);
        else response.sendRedirect(redirectUrl);
    }

    private void sendTextError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("text/plain;charset=UTF-8");
        response.getWriter().write(message == null ? "" : message);
    }

    private String roomUrl(String contextPath, String roomNo) throws IOException {
        if (Room.PUBLIC_NO.equals(roomNo)) return contextPath + "/chatForm.jsp";
        return contextPath + "/chatForm.jsp?room=" + URLEncoder.encode(roomNo, "UTF-8");
    }

    private String value(String input) {
        return input == null ? "" : input;
    }
}
