package cn.onlinechat.web;

import cn.onlinechat.config.ApplicationConfig;

import javax.servlet.ServletContext;
import javax.servlet.ServletContextEvent;
import javax.servlet.ServletContextListener;
import javax.servlet.annotation.WebListener;

@WebListener
public class AppContextListener implements ServletContextListener {
    private static final String APPLICATION = ApplicationConfig.class.getName();

    public static ApplicationConfig services(ServletContext context) {
        return (ApplicationConfig) context.getAttribute(APPLICATION);
    }

    @Override
    public void contextInitialized(ServletContextEvent event) {
        ServletContext context = event.getServletContext();
        try {
            ApplicationConfig services = new ApplicationConfig(ApplicationConfig.dataDirectory(),
                    context.getRealPath("/WEB-INF/data/school.mdb"), context.getContextPath());
            context.setAttribute(APPLICATION, services);
        } catch (Exception exception) {
            throw new IllegalStateException("无法初始化 Access 数据库", exception);
        }
    }

    @Override
    public void contextDestroyed(ServletContextEvent event) { }
}
