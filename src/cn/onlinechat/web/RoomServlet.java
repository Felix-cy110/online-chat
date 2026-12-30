package cn.onlinechat.web;

import cn.onlinechat.exception.RoomAccessException;
import cn.onlinechat.model.AccessResult;
import cn.onlinechat.model.ApplyResult;
import cn.onlinechat.model.Customer;
import cn.onlinechat.model.DmConversation;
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

@WebServlet(urlPatterns = {"/roomAction", "/roomsSidebar"})
public class RoomServlet extends BaseServlet {
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        response.setHeader("Cache-Control", "no-store, no-cache, must-revalidate");
        if (!"/roomsSidebar".equals(request.getServletPath())) {
            response.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
            return;
        }
        Customer viewer = (Customer) request.getSession(false).getAttribute("customer");
        String currentRoom = Room.normalizeRoomNo(request.getParameter("current"));
        try {
            AccessResult access = services.rooms().checkAccess(currentRoom, viewer.getAccount());
            if (access.isAllowed()) {
                request.setAttribute("currentRoomObj", access.getRoom());
            }
            RoomSidebar.prepare(request, services, viewer.getAccount(), currentRoom, services.presence().getOnlineAccounts());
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
        if (expectedToken == null || !expectedToken.equals(TextUtils.orEmpty(request.getParameter("token")))) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        boolean ajax = "1".equals(request.getHeader("X-Chat-Action"));
        String action = TextUtils.orEmpty(request.getParameter("action"));
        String currentRoom = Room.normalizeRoomNo(request.getParameter("currentRoom"));
        String roomNo = TextUtils.trimToEmpty(request.getParameter("roomNo"));
        if (roomNo.isEmpty()) roomNo = TextUtils.trimToEmpty(request.getParameter("room"));
        String targetAccount = TextUtils.trimToEmpty(request.getParameter("account"));
        String contextPath = request.getContextPath();
        String fallbackUrl = UrlUtils.roomUrl(contextPath, currentRoom);

        try {
            if ("openDm".equals(action)) {
                DmConversation dm = services.dms().openDm(session.getId(), targetAccount);
                String target = UrlUtils.roomUrl(contextPath, dm.getDmNo());
                redirect(response, ajax, target);
                return;
            }
            if ("create".equals(action)) {
                Room created = services.rooms().createRoom(session.getId(), roomNo,
                        request.getParameter("name"), request.getParameter("description"));
                session.setAttribute("roomNotice", "已创建房间「" + created.getName() + "」，房间号：" + created.getRoomNo());
                String target = UrlUtils.roomUrl(contextPath, created.getRoomNo());
                redirect(response, ajax, target);
                return;
            }
            if ("update".equals(action)) {
                Room updated = services.rooms().updateRoom(session.getId(), roomNo,
                        request.getParameter("name"),
                        request.getParameter("description"),
                        request.getParameter("announcement"));
                if (ajax) {
                    response.setStatus(HttpServletResponse.SC_NO_CONTENT);
                } else {
                    session.setAttribute("roomNotice", "房间信息已保存。");
                    String rawCurrent = TextUtils.trimToEmpty(request.getParameter("currentRoom"));
                    response.sendRedirect(UrlUtils.roomUrl(contextPath, rawCurrent.isEmpty() ? updated.getRoomNo() : currentRoom));
                }
                return;
            }
            if ("apply".equals(action)) {
                ApplyResult result = services.rooms().applyToJoin(session.getId(), roomNo);
                String redirectTarget = fallbackUrl;
                switch (result.getOutcome()) {
                    case SUBMITTED:
                        session.setAttribute("roomNotice", "已提交加入房间「" + result.getRoom().getName() + "」的申请，请等待房主同意。");
                        break;
                    case ALREADY_MEMBER:
                        session.setAttribute("roomNotice", "您已经是房间「" + result.getRoom().getName() + "」的成员。");
                        redirectTarget = UrlUtils.roomUrl(contextPath, result.getRoom().getRoomNo());
                        break;
                    case ALREADY_PENDING:
                        session.setAttribute("roomNotice", "您已提交过加入房间「" + result.getRoom().getName() + "」的申请，请等待房主审批。");
                        break;
                    case NOT_FOUND:
                        session.setAttribute("roomNotice", "未找到房间号「" + roomNo + "」，请核对后重试。");
                        break;
                    case CLOSED:
                        session.setAttribute("roomNotice", "房间「" + result.getRoom().getName() + "」已被房主注销，无法加入。");
                        break;
                }
                redirect(response, ajax, redirectTarget);
                return;
            }
            if ("cancelApply".equals(action)) {
                services.rooms().cancelOrDismissRequest(session.getId(), roomNo);
                finishSimple(response, ajax, fallbackUrl);
                return;
            }
            if ("approve".equals(action)) {
                if (targetAccount.isEmpty()) throw new IllegalArgumentException("缺少成员账号。");
                services.rooms().approveRequest(session.getId(), roomNo, targetAccount);
                finishSimple(response, ajax, UrlUtils.roomUrl(contextPath, roomNo));
                return;
            }
            if ("reject".equals(action)) {
                if (targetAccount.isEmpty()) throw new IllegalArgumentException("缺少成员账号。");
                services.rooms().rejectRequest(session.getId(), roomNo, targetAccount);
                finishSimple(response, ajax, UrlUtils.roomUrl(contextPath, roomNo));
                return;
            }
            if ("kick".equals(action)) {
                if (targetAccount.isEmpty()) throw new IllegalArgumentException("缺少成员账号。");
                services.rooms().kickMember(session.getId(), roomNo, targetAccount);
                finishSimple(response, ajax, UrlUtils.roomUrl(contextPath, roomNo));
                return;
            }
            if ("leave".equals(action)) {
                services.rooms().leaveRoom(session.getId(), roomNo);
                session.setAttribute("roomNotice", "已退出房间。");
                String home = contextPath + "/chatForm.jsp";
                redirect(response, ajax, home);
                return;
            }
            if ("dissolve".equals(action)) {
                Room dissolved = services.rooms().dissolveRoom(session.getId(), roomNo);
                session.setAttribute("roomNotice", "已注销房间「" + dissolved.getName() + "」。");
                String home = contextPath + "/chatForm.jsp";
                redirect(response, ajax, home);
                return;
            }
            throw new IllegalArgumentException("不支持的操作。");
        } catch (RoomAccessException denied) {
            session.setAttribute("roomNotice", denied.getMessage());
            String home = contextPath + "/chatForm.jsp";
            if (ajax) {
                response.setHeader("X-Room-Redirect", home);
                sendTextError(response, denied.getAccess().getHttpStatus(), denied.getMessage());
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

    private void redirect(HttpServletResponse response, boolean ajax, String url) throws IOException {
        if (ajax) {
            response.setHeader("X-Room-Redirect", url);
            response.setStatus(HttpServletResponse.SC_NO_CONTENT);
        } else {
            response.sendRedirect(url);
        }
    }

    private void finishSimple(HttpServletResponse response, boolean ajax, String redirectUrl) throws IOException {
        if (ajax) response.setStatus(HttpServletResponse.SC_NO_CONTENT);
        else response.sendRedirect(redirectUrl);
    }
}
