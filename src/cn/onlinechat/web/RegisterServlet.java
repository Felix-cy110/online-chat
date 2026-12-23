package cn.onlinechat.web;

import cn.onlinechat.dao.CustomerDao;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

@WebServlet("/registerAction")
public class RegisterServlet extends HttpServlet {
    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        request.setCharacterEncoding("UTF-8");
        String account = trim(request.getParameter("account"));
        String password = request.getParameter("password");
        String name = trim(request.getParameter("name"));
        password = password == null ? "" : password;

        if (account.isEmpty() || password.trim().isEmpty() || name.isEmpty()) {
            showError(request, response, account, name, "请填写账号、密码和姓名。");
            return;
        }
        if (account.length() > 40 || password.length() > 40 || name.length() > 40) {
            showError(request, response, account, name, "账号、密码和姓名不能超过 40 个字符。");
            return;
        }

        try {
            CustomerDao dao = (CustomerDao) getServletContext().getAttribute(AppContextListener.CUSTOMER_DAO);
            if (!dao.register(account, password, name)) {
                showError(request, response, account, name, "该账号已被注册，请换一个账号。");
                return;
            }
            response.sendRedirect(request.getContextPath() + "/loginForm.jsp?registered=1&account="
                    + java.net.URLEncoder.encode(account, "UTF-8"));
        } catch (Exception exception) {
            throw new ServletException("注册账号失败", exception);
        }
    }

    private void showError(HttpServletRequest request, HttpServletResponse response, String account,
                           String name, String error) throws ServletException, IOException {
        request.setAttribute("account", account);
        request.setAttribute("name", name);
        request.setAttribute("error", error);
        request.getRequestDispatcher("/registerForm.jsp").forward(request, response);
    }

    private String trim(String value) { return value == null ? "" : value.trim(); }
}
