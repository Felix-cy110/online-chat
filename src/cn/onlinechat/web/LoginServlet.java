package cn.onlinechat.web;

import cn.onlinechat.dao.CustomerDao;
import cn.onlinechat.model.Customer;
import cn.onlinechat.service.ChatRoom;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.time.Instant;

@WebServlet("/loginAction")
public class LoginServlet extends HttpServlet {
    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        request.setCharacterEncoding("UTF-8");
        String account = trim(request.getParameter("account"));
        String password = request.getParameter("password");
        try {
            CustomerDao customerDao = (CustomerDao) getServletContext().getAttribute(AppContextListener.CUSTOMER_DAO);
            Customer customer = customerDao.authenticate(account, password == null ? "" : password);
            if (customer == null) {
                request.setAttribute("error", "账号或密码不正确，请重试。");
                request.getRequestDispatcher("/loginForm.jsp").forward(request, response);
                return;
            }
            HttpSession session = request.getSession(true);
            session.setAttribute("customer", customer);
            ChatRoom room = (ChatRoom) getServletContext().getAttribute(AppContextListener.CHAT_ROOM);
            if (!room.join(session.getId(), customer)) {
                session.invalidate();
                request.setAttribute("error", "该账号已经在线，请使用其他账号登录。");
                request.getRequestDispatcher("/loginForm.jsp").forward(request, response);
                return;
            }
            String token = customerDao.issueLoginToken(customer.getAccount(),
                    Instant.now().plusSeconds(LoginCookies.MAX_AGE_SECONDS));
            room.updateToken(session.getId(), token);
            LoginCookies.write(request, response, token);
            response.sendRedirect(request.getContextPath() + "/chatForm.jsp");
        } catch (Exception exception) {
            throw new ServletException("登录失败", exception);
        }
    }

    private String trim(String value) { return value == null ? "" : value.trim(); }
}
