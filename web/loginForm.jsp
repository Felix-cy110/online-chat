<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ include file="/WEB-INF/html.jspf" %>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>登录 · 在线交流系统</title>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/assets/style.css?v=campus1">
    <script>if (window.top !== window.self) window.top.location.replace(window.location.href);</script>
</head>
<body class="login-page">
<main class="login-card">
    <h1>欢迎登录在线交流系统</h1>
    <%@ include file="/WEB-INF/notice.jspf" %>
    <form class="account-form" action="${pageContext.request.contextPath}/loginAction" method="post">
        <label for="account">账号</label>
        <input id="account" name="account" autocomplete="username" required maxlength="40"
               value="<%= escape(request.getParameter("account")) %>" autofocus>
        <label for="password">密码</label>
        <input id="password" name="password" type="password" autocomplete="current-password" required maxlength="100">
        <div class="actions">
            <button type="submit">登录</button>
            <a class="secondary" href="${pageContext.request.contextPath}/registerForm.jsp">注册账号</a>
        </div>
    </form>
</main>
</body>
</html>
