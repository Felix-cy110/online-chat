package cn.onlinechat.web;

import cn.onlinechat.dao.CustomerDao;
import cn.onlinechat.model.Customer;
import cn.onlinechat.model.Profile;
import cn.onlinechat.service.ChatRoom;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;
import java.time.Instant;

@WebServlet(urlPatterns = {"/profileForm", "/profileAction", "/profileCard"})
public class ProfileServlet extends HttpServlet {
    private CustomerDao dao;
    private ChatRoom room;

    @Override
    public void init() {
        dao = (CustomerDao) getServletContext().getAttribute(AppContextListener.CUSTOMER_DAO);
        room = (ChatRoom) getServletContext().getAttribute(AppContextListener.CHAT_ROOM);
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        response.setHeader("Cache-Control", "no-store");
        if ("/profileAction".equals(request.getServletPath())) {
            response.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
            return;
        }
        Customer viewer = (Customer) request.getSession(false).getAttribute("customer");
        boolean card = "/profileCard".equals(request.getServletPath());
        String account = card ? request.getParameter("account") : viewer.getAccount();
        if (account == null || account.length() > 40) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        try {
            Profile profile = dao.profile(account);
            if (profile == null) {
                response.sendError(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
            request.setAttribute("profile", profile);
            if (card) {
                request.getRequestDispatcher("/WEB-INF/profileCard.jsp").forward(request, response);
            } else {
                if (request.getSession().getAttribute("profileToken") == null)
                    request.getSession().setAttribute("profileToken", java.util.UUID.randomUUID().toString());
                String backParam = request.getParameter("room");
                if (backParam == null || backParam.trim().isEmpty()) {
                    backParam = (String) request.getSession().getAttribute("activeRoom");
                }
                request.setAttribute("backRoom", ChatRoom.normalizeRoomNo(backParam));
                request.setAttribute("notice", request.getSession().getAttribute("profileNotice"));
                request.getSession().removeAttribute("profileNotice");
                request.getRequestDispatcher("/profile.jsp").forward(request, response);
            }
        } catch (SQLException failure) {
            throw new ServletException("无法读取个人资料", failure);
        }
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        response.setHeader("Cache-Control", "no-store");
        if (!"/profileAction".equals(request.getServletPath())) {
            response.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
            return;
        }
        request.setCharacterEncoding("UTF-8");
        if (!value(request.getParameter("token")).equals(request.getSession(false).getAttribute("profileToken"))) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        Customer old = (Customer) request.getSession(false).getAttribute("customer");
        String name = value(request.getParameter("name")).trim();
        String bio = value(request.getParameter("bio")).replace("\r\n", "\n").trim();
        String department = value(request.getParameter("department")).trim();
        String phone = value(request.getParameter("phone")).trim();
        String email = value(request.getParameter("email")).trim();
        String currentPassword = value(request.getParameter("currentPassword"));
        String newPassword = value(request.getParameter("newPassword"));
        String confirmPassword = value(request.getParameter("confirmPassword"));
        String error = null;
        if (name.isEmpty() || name.length() > 40) error = "姓名不能为空，且不能超过 40 个字符。";
        else if (bio.length() > 500) error = "个人简介不能超过 500 个字符。";
        else if (department.length() > 60) error = "部门不能超过 60 个字符。";
        else if (phone.length() > 40) error = "手机号不能超过 40 个字符。";
        else if (email.length() > 100) error = "邮箱不能超过 100 个字符。";
        else if (!email.isEmpty() && !email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) error = "请输入有效的邮箱地址，或留空。";
        else if (!newPassword.isEmpty() && currentPassword.isEmpty()) error = "修改密码前，请输入当前密码。";
        else if (!newPassword.isEmpty() && (newPassword.trim().isEmpty() || newPassword.length() < 6 || newPassword.length() > 40)) error = "新密码需要为 6 到 40 个字符，不能全为空格。";
        else if (!newPassword.equals(confirmPassword)) error = "两次输入的新密码不一致。";

        Profile submitted = new Profile(old.getAccount(), name, bio, department, phone, email);
        if (error == null) {
            try {
                if (!dao.saveProfile(submitted, currentPassword, newPassword)) {
                    error = "当前密码不正确，请检查后重试。";
                }
            } catch (SQLException failure) {
                getServletContext().log("个人资料保存失败", failure);
                error = "资料未能保存，请稍后重试。";
            }
        }
        if (error != null) {
            request.setAttribute("error", error);
            request.setAttribute("profile", submitted);
            request.getRequestDispatcher("/profile.jsp").forward(request, response);
            return;
        }
        Customer updated = new Customer(old.getAccount(), name);
        request.getSession(false).setAttribute("customer", updated);
        room.updateProfile(request.getSession(false).getId(), updated);
        if (!newPassword.isEmpty()) {
            try {
                String token = dao.issueLoginToken(old.getAccount(),
                        Instant.now().plusSeconds(LoginCookies.MAX_AGE_SECONDS));
                room.updateToken(request.getSession(false).getId(), token);
                LoginCookies.write(request, response, token);
            } catch (SQLException failure) {
                getServletContext().log("刷新登录凭证失败", failure);
            }
        }
        request.getSession(false).setAttribute("profileNotice", newPassword.isEmpty() ? "个人资料已保存。" : "个人资料和密码已更新。");
        response.sendRedirect(request.getContextPath() + "/profileForm");
    }

    private String value(String input) { return input == null ? "" : input; }
}
