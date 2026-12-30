package cn.onlinechat.web;

import cn.onlinechat.exception.ValidationException;
import cn.onlinechat.utils.TextUtils;
import cn.onlinechat.utils.UrlUtils;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.SQLException;

@WebServlet("/registerAction")
public class RegisterServlet extends BaseServlet {
    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        request.setCharacterEncoding("UTF-8");
        String account = TextUtils.trimToEmpty(request.getParameter("account"));
        String password = TextUtils.orEmpty(request.getParameter("password"));
        String name = TextUtils.trimToEmpty(request.getParameter("name"));

        try {
            services.customers().register(account, password, name);
            response.sendRedirect(request.getContextPath() + "/loginForm.jsp?registered=1&account="
                    + UrlUtils.encode(account));
        } catch (ValidationException invalid) {
            showError(request, response, account, name, invalid.getMessage());
        } catch (SQLException exception) {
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
}
