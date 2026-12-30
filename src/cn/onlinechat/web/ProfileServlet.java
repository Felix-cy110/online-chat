package cn.onlinechat.web;

import cn.onlinechat.exception.ValidationException;
import cn.onlinechat.model.Customer;
import cn.onlinechat.model.Profile;
import cn.onlinechat.model.Room;
import cn.onlinechat.utils.TextUtils;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.SQLException;
import java.util.UUID;

@WebServlet(urlPatterns = {"/profileForm", "/profileAction", "/profileCard"})
public class ProfileServlet extends BaseServlet {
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
            Profile profile = services.customers().profile(account);
            if (profile == null) {
                response.sendError(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
            request.setAttribute("profile", profile);
            if (card) {
                request.getRequestDispatcher("/WEB-INF/profileCard.jsp").forward(request, response);
            } else {
                if (request.getSession().getAttribute("profileToken") == null)
                    request.getSession().setAttribute("profileToken", UUID.randomUUID().toString());
                String backParam = request.getParameter("room");
                if (backParam == null || backParam.trim().isEmpty()) {
                    backParam = (String) request.getSession().getAttribute("activeRoom");
                }
                request.setAttribute("backRoom", Room.normalizeRoomNo(backParam));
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
        if (!TextUtils.orEmpty(request.getParameter("token")).equals(request.getSession(false).getAttribute("profileToken"))) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        Customer old = (Customer) request.getSession(false).getAttribute("customer");
        String name = TextUtils.trimToEmpty(request.getParameter("name"));
        String bio = TextUtils.normalizeMultiline(request.getParameter("bio"));
        String department = TextUtils.trimToEmpty(request.getParameter("department"));
        String phone = TextUtils.trimToEmpty(request.getParameter("phone"));
        String email = TextUtils.trimToEmpty(request.getParameter("email"));
        String currentPassword = TextUtils.orEmpty(request.getParameter("currentPassword"));
        String newPassword = TextUtils.orEmpty(request.getParameter("newPassword"));
        String confirmPassword = TextUtils.orEmpty(request.getParameter("confirmPassword"));
        Profile submitted = new Profile(old.getAccount(), name, bio, department, phone, email);
        String error = null;
        try {
            services.customers().saveProfile(submitted, currentPassword, newPassword, confirmPassword);
        } catch (ValidationException invalid) {
            error = invalid.getMessage();
        } catch (SQLException failure) {
            getServletContext().log("个人资料保存失败", failure);
            error = "资料未能保存，请稍后重试。";
        }
        if (error != null) {
            request.setAttribute("error", error);
            request.setAttribute("profile", submitted);
            request.getRequestDispatcher("/profile.jsp").forward(request, response);
            return;
        }
        Customer updated = new Customer(old.getAccount(), name);
        request.getSession(false).setAttribute("customer", updated);
        services.presence().updateProfile(request.getSession(false).getId(), updated);
        // 密码修改已提交，旧凭证也已撤销。重新签发失败只影响后续自动登录。
        if (!newPassword.isEmpty()) {
            try {
                String token = services.customers().issueLoginToken(old.getAccount());
                services.presence().updateToken(request.getSession(false).getId(), token);
                LoginCookies.write(request, response, token);
            } catch (SQLException failure) {
                getServletContext().log("刷新登录凭证失败", failure);
            }
        }
        request.getSession(false).setAttribute("profileNotice", newPassword.isEmpty() ? "个人资料已保存。" : "个人资料和密码已更新。");
        response.sendRedirect(request.getContextPath() + "/profileForm");
    }
}
