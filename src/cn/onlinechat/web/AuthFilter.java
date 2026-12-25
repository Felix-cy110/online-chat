package cn.onlinechat.web;

import cn.onlinechat.dao.CustomerDao;
import cn.onlinechat.model.Customer;
import cn.onlinechat.service.ChatRoom;

import javax.servlet.Filter;
import javax.servlet.FilterChain;
import javax.servlet.FilterConfig;
import javax.servlet.ServletContext;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.annotation.WebFilter;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.sql.SQLException;

@WebFilter(urlPatterns = {"/loginForm.jsp", "/loginAction", "/registerForm.jsp", "/registerAction",
        "/chatForm.jsp", "/msgs.jsp", "/chatAction", "/logoutAction", "/attachment", "/avatar",
        "/profileForm", "/profileAction", "/profileCard", "/roomAction", "/roomsSidebar", "/searchMessages"})
public class AuthFilter implements Filter {
    @Override public void init(FilterConfig filterConfig) { }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain) throws IOException, ServletException {
        HttpServletRequest httpRequest = (HttpServletRequest) request;
        HttpServletResponse httpResponse = (HttpServletResponse) response;
        HttpSession session = httpRequest.getSession(false);
        Customer customer = session == null ? null : (Customer) session.getAttribute("customer");
        String path = httpRequest.getServletPath();
        if (customer == null && !"/logoutAction".equals(path)) {
            String token = LoginCookies.read(httpRequest);
            if (token != null) {
                ServletContext context = httpRequest.getServletContext();
                CustomerDao customerDao = (CustomerDao) context.getAttribute(AppContextListener.CUSTOMER_DAO);
                ChatRoom chatRoom = (ChatRoom) context.getAttribute(AppContextListener.CHAT_ROOM);
                try {
                    Customer restored = customerDao.findCustomerByToken(token);
                    if (restored != null) {
                        HttpSession newSession = httpRequest.getSession(true);
                        if (chatRoom.restoreByToken(newSession.getId(), restored, token)) {
                            newSession.setAttribute("customer", restored);
                            customer = restored;
                        } else {
                            newSession.invalidate();
                        }
                    } else {
                        LoginCookies.clear(httpRequest, httpResponse);
                    }
                } catch (SQLException failure) {
                    context.log("自动恢复登录状态失败", failure);
                }
            }
        }
        if (customer != null && ("/loginForm.jsp".equals(path) || "/loginAction".equals(path)
                || "/registerForm.jsp".equals(path) || "/registerAction".equals(path))) {
            httpResponse.sendRedirect(httpRequest.getContextPath() + "/chatForm.jsp");
            return;
        }
        if (customer == null) {
            if ("/logoutAction".equals(path)) {
                chain.doFilter(request, response);
                return;
            }
            if ("/attachment".equals(path) || "/avatar".equals(path) || "/profileCard".equals(path) || "/roomsSidebar".equals(path)
                    || "/searchMessages".equals(path)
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
