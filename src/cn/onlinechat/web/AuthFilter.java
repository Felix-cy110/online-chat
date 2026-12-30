package cn.onlinechat.web;

import cn.onlinechat.config.ApplicationConfig;
import cn.onlinechat.model.Customer;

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
        ServletContext context = httpRequest.getServletContext();
        ApplicationConfig services = AppContextListener.services(context);
        // 容器中的会话可能尚未过期，但其账号已经在别处重新登录，需核对在线绑定。
        boolean kicked = false;
        if (session != null && customer != null && services != null
                && !services.presence().isSessionActive(session.getId(), customer.getAccount())) {
            kicked = services.presence().isDisplaced(session.getId());
            try {
                session.invalidate();
            } catch (IllegalStateException ignored) { }
            session = null;
            customer = null;
        }
        if (customer == null) {
            // 旧会话可能已被主动销毁，仍可用浏览器带来的原会话标识判断失效原因。
            String requestedSid = httpRequest.getRequestedSessionId();
            if (requestedSid != null && services != null && services.presence().isDisplaced(requestedSid)) {
                kicked = true;
            }
        }
        // 退出请求直接交给注销逻辑，避免用即将删除的凭证重新触发上线。
        if (customer == null && !"/logoutAction".equals(path)) {
            String token = LoginCookies.read(httpRequest);
            if (token != null) {
                try {
                    Customer restored = services.customers().findCustomerByToken(token);
                    if (restored != null) {
                        HttpSession newSession = httpRequest.getSession(true);
                        if (services.presence().restoreByToken(newSession.getId(), restored, token)) {
                            newSession.setAttribute("customer", restored);
                            customer = restored;
                            kicked = false;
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
            if ("/loginForm.jsp".equals(path) || "/loginAction".equals(path)
                    || "/registerForm.jsp".equals(path) || "/registerAction".equals(path)) {
                chain.doFilter(request, response);
                return;
            }
            String loginUrl = httpRequest.getContextPath() + "/loginForm.jsp" + (kicked ? "?kicked=1" : "");
            // 文件和局部刷新请求返回 401，避免客户端把登录页当作图片、附件或页面片段处理。
            if ("/attachment".equals(path) || "/avatar".equals(path) || "/profileCard".equals(path) || "/roomsSidebar".equals(path)
                    || "/searchMessages".equals(path)
                    || ("/roomAction".equals(path) && "1".equals(httpRequest.getHeader("X-Chat-Action")))) {
                if (kicked) httpResponse.setHeader("X-Auth-Redirect", loginUrl);
                httpResponse.sendError(HttpServletResponse.SC_UNAUTHORIZED);
                return;
            }
            httpResponse.sendRedirect(loginUrl);
            return;
        }
        chain.doFilter(request, response);
    }

    @Override public void destroy() { }
}
