<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ page import="cn.onlinechat.model.Customer" %>
<%
    Customer customer = (Customer) session.getAttribute("customer");
    if (customer == null) { response.sendRedirect(request.getContextPath() + "/loginForm.jsp"); return; }
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8"><meta name="viewport" content="width=device-width, initial-scale=1">
    <title>聊天室 · 在线交流系统</title>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/assets/style.css?v=20261223">
</head>
<body class="chat-page">
<main class="chat-shell">
    <header class="chat-header">
        <h1>欢迎<%= customer.getName() %>聊天</h1>
    </header>
    <section class="chat-layout">
        <div class="conversation-panel">
            <div class="panel-heading"><h2>聊天</h2><span class="live-dot">消息</span></div>
            <iframe class="messages-frame" src="${pageContext.request.contextPath}/msgs.jsp?view=messages" title="聊天消息"></iframe>
            <form class="composer" action="${pageContext.request.contextPath}/chatAction" method="post">
                <label class="sr-only" for="msg">输入聊天信息</label>
                <input id="msg" name="msg" type="text" maxlength="500" placeholder="" autocomplete="off" required>
                <button type="submit" class="primary-button">发送</button>
            </form>
        </div>
        <aside class="online-panel">
            <div class="panel-heading"><h2>当前在线</h2><span class="online-count">用户</span></div>
            <iframe class="users-frame" src="${pageContext.request.contextPath}/msgs.jsp?view=users" title="当前在线用户"></iframe>
            <a class="logout-link" href="${pageContext.request.contextPath}/logoutAction">退出登录</a>
        </aside>
    </section>
    <footer class="chat-footer">请保持友善，让交流更轻松。</footer>
</main>
</body>
</html>
