package cn.onlinechat.web;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import java.io.IOException;
import java.sql.SQLException;

@WebServlet("/logoutAction")
public class LogoutServlet extends BaseServlet {
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String token = LoginCookies.read(request);
        if (token != null) {
            try {
                services.customers().deleteLoginToken(token);
            } catch (SQLException failure) {
                getServletContext().log("清理登录凭证失败", failure);
            }
        }
        LoginCookies.clear(request, response);
        HttpSession session = request.getSession(false);
        if (session != null) {
            services.presence().logout(session.getId());
            session.invalidate();
        }
        response.sendRedirect(request.getContextPath() + "/loginForm.jsp");
    }
}
