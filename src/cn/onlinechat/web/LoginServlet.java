package cn.onlinechat.web;

import cn.onlinechat.model.Customer;
import cn.onlinechat.utils.TextUtils;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import java.io.IOException;
import java.util.List;

@WebServlet("/loginAction")
public class LoginServlet extends BaseServlet {
    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        request.setCharacterEncoding("UTF-8");
        String account = TextUtils.trimToEmpty(request.getParameter("account"));
        String password = TextUtils.orEmpty(request.getParameter("password"));
        try {
            Customer customer = services.customers().authenticate(account, password);
            if (customer == null) {
                request.setAttribute("error", "账号或密码不正确，请重试。");
                request.getRequestDispatcher("/loginForm.jsp").forward(request, response);
                return;
            }
            String token = services.customers().issueLoginToken(customer.getAccount());
            HttpSession session = request.getSession(true);
            session.setAttribute("customer", customer);
            List<String> displaced = services.presence().join(session.getId(), customer, token);
            for (String oldSessionId : displaced) {
                SessionCleanupListener.invalidateQuietly(oldSessionId);
            }
            LoginCookies.write(request, response, token);
            response.sendRedirect(request.getContextPath() + "/chatForm.jsp");
        } catch (Exception exception) {
            throw new ServletException("登录失败", exception);
        }
    }
}
