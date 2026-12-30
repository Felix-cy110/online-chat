package cn.onlinechat.web;

import cn.onlinechat.config.ChatConfig;

import javax.servlet.http.Cookie;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

public final class LoginCookies {
    public static final String COOKIE_NAME = "onlinechat_token";

    private LoginCookies() { }

    public static String read(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) return null;
        for (Cookie cookie : cookies) {
            if (COOKIE_NAME.equals(cookie.getName())) {
                String value = cookie.getValue();
                return value == null || value.isEmpty() ? null : value;
            }
        }
        return null;
    }

    public static void write(HttpServletRequest request, HttpServletResponse response, String token) {
        Cookie cookie = new Cookie(COOKIE_NAME, token);
        cookie.setHttpOnly(true);
        cookie.setMaxAge(ChatConfig.LOGIN_TOKEN_SECONDS);
        cookie.setPath(cookiePath(request));
        cookie.setSecure(request.isSecure());
        response.addCookie(cookie);
    }

    public static void clear(HttpServletRequest request, HttpServletResponse response) {
        Cookie cookie = new Cookie(COOKIE_NAME, "");
        cookie.setHttpOnly(true);
        cookie.setMaxAge(0);
        cookie.setPath(cookiePath(request));
        cookie.setSecure(request.isSecure());
        response.addCookie(cookie);
    }

    // 写入和清除必须使用相同路径，部署在根上下文时显式使用根路径。
    private static String cookiePath(HttpServletRequest request) {
        String contextPath = request.getContextPath();
        return contextPath == null || contextPath.isEmpty() ? "/" : contextPath;
    }
}
