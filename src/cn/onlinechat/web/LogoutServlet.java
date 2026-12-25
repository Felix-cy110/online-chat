package cn.onlinechat.web;

import cn.onlinechat.dao.CustomerDao;
import cn.onlinechat.service.ChatRoom;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.sql.SQLException;

@WebServlet("/logoutAction")
public class LogoutServlet extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String token = LoginCookies.read(request);
        if (token != null) {
            CustomerDao customerDao = (CustomerDao) getServletContext().getAttribute(AppContextListener.CUSTOMER_DAO);
            try {
                customerDao.deleteLoginToken(token);
            } catch (SQLException failure) {
                getServletContext().log("清理登录凭证失败", failure);
            }
        }
        LoginCookies.clear(request, response);
        HttpSession session = request.getSession(false);
        if (session != null) {
            ((ChatRoom) getServletContext().getAttribute(AppContextListener.CHAT_ROOM)).logout(session.getId());
            session.invalidate();
        }
        response.sendRedirect(request.getContextPath() + "/loginForm.jsp");
    }
}
