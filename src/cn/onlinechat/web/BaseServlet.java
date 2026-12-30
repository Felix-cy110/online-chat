package cn.onlinechat.web;

import cn.onlinechat.config.ApplicationConfig;
import cn.onlinechat.utils.TextUtils;

import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletResponse;

import java.io.IOException;

public abstract class BaseServlet extends HttpServlet {
    protected ApplicationConfig services;

    @Override
    public void init() {
        services = AppContextListener.services(getServletContext());
    }

    protected static void sendTextError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("text/plain;charset=UTF-8");
        response.getWriter().write(TextUtils.orEmpty(message));
    }
}
