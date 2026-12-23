<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8"><meta name="viewport" content="width=device-width, initial-scale=1">
    <title>登录 · 在线交流系统</title>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/assets/style.css?v=20261223">
</head>
<body class="login-page">
<main class="login-card">
    <h1>★★欢迎登录在线交流系统★★</h1>
    <% if (request.getAttribute("error") != null) { %>
    <div class="alert" role="alert"><%= request.getAttribute("error") %></div>
    <% } %>
    <form action="${pageContext.request.contextPath}/loginAction" method="post">
        <div class="login-row">
            <label for="account">输入账号：</label>
            <input id="account" name="account" type="text" autocomplete="username" required maxlength="40" autofocus>
        </div>
        <div class="login-row">
            <label for="password">输入密码：</label>
            <input id="password" name="password" type="password" autocomplete="current-password" required maxlength="100">
            <button type="submit" class="primary-button">登录</button>
        </div>
    </form>
    <p class="demo-hint">体验账号：0001 / 123456　或　0002 / 123456</p>
</main>
</body>
</html>
