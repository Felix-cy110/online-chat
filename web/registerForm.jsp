<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ include file="/WEB-INF/html.jspf" %>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>注册账号 · 在线交流系统</title>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/assets/style.css?v=campus1">
</head>
<body class="login-page">
<main class="login-card">
    <h1>注册在线交流账号</h1>
    <%@ include file="/WEB-INF/notice.jspf" %>
    <form class="account-form" action="${pageContext.request.contextPath}/registerAction" method="post">
        <label for="account">账号</label>
        <input id="account" name="account" autocomplete="username" required maxlength="40"
               value="<%= escape((String) request.getAttribute("account")) %>" autofocus>
        <label for="name">姓名</label>
        <input id="name" name="name" autocomplete="name" required maxlength="40"
               value="<%= escape((String) request.getAttribute("name")) %>">
        <label for="password">密码</label>
        <input id="password" name="password" type="password" autocomplete="new-password" required maxlength="40">
        <div class="actions">
            <button type="submit">注册</button>
            <a class="secondary" href="${pageContext.request.contextPath}/loginForm.jsp">返回登录</a>
        </div>
    </form>
</main>
</body>
</html>
