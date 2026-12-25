package cn.onlinechat.web;

import cn.onlinechat.model.Customer;
import cn.onlinechat.service.ChatRoom;

import javax.servlet.Filter;
import javax.servlet.FilterChain;
import javax.servlet.FilterConfig;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.annotation.WebFilter;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;

@WebFilter(urlPatterns = {"/loginForm.jsp", "/loginAction", "/registerForm.jsp", "/registerAction",
        "/chatForm.jsp", "/msgs.jsp", "/chatAction", "/logoutAction", "/attachment",
        "/profileForm", "/profileAction", "/profileCard", "/roomAction", "/roomsSidebar"})
public class AuthFilter implements Filter {
    @Override public void init(FilterConfig filterConfig) { }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain) throws IOException, ServletException {
        HttpServletRequest httpRequest = (HttpServletRequest) request;
        HttpServletResponse httpResponse = (HttpServletResponse) response;
        HttpSession session = httpRequest.getSession(false);
        Customer customer = session == null ? null : (Customer) session.getAttribute("customer");
        String path = httpRequest.getServletPath();
        if (customer != null && ("/loginForm.jsp".equals(path) || "/loginAction".equals(path)
                || "/registerForm.jsp".equals(path) || "/registerAction".equals(path))) {
            httpResponse.sendRedirect(httpRequest.getContextPath() + "/chatForm.jsp");
            return;
        }
        if (customer == null) {
            if ("/attachment".equals(path) || "/profileCard".equals(path) || "/roomsSidebar".equals(path)
                    || ("/roomAction".equals(path) && "1".equals(httpRequest.getHeader("X-Chat-Action")))) {
                httpResponse.sendError(HttpServletResponse.SC_UNAUTHORIZED);
                return;
            }
            if ("/loginForm.jsp".equals(path) || "/loginAction".equals(path)
                    || "/registerForm.jsp".equals(path) || "/registerAction".equals(path)) {
                chain.doFilter(request, response);
                return;
            }
            httpResponse.sendRedirect(httpRequest.getContextPath() + "/loginForm.jsp");
            return;
        }
        chain.doFilter(request, response);
    }

    @Override public void destroy() { }
}
