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
    <link rel="stylesheet" href="${pageContext.request.contextPath}/assets/style.css">
</head>
<body class="chat-page">
<main class="chat-shell">
    <header class="chat-header">
        <div><p class="eyebrow">ONLINE CHAT ROOM</p><h1>在线交流</h1></div>
        <div class="user-chip"><span class="avatar"><%= customer.getName().substring(0, 1) %></span><span>欢迎，<strong><%= customer.getName() %></strong></span></div>
    </header>
    <section class="chat-layout">
        <div class="conversation-panel">
            <div class="panel-heading"><div><h2>公共聊天室</h2><p>和在线的同学分享想法</p></div><span class="live-dot">实时更新</span></div>
            <iframe class="messages-frame" src="${pageContext.request.contextPath}/msgs.jsp" title="聊天消息"></iframe>
            <form class="composer" action="${pageContext.request.contextPath}/chatAction" method="post">
                <label class="sr-only" for="msg">输入聊天信息</label>
                <input id="msg" name="msg" type="text" maxlength="500" placeholder="输入一条友善的消息…" autocomplete="off" required>
                <button type="submit" class="primary-button">发送</button>
            </form>
        </div>
        <aside class="online-panel">
            <div class="panel-heading"><div><h2>当前在线</h2><p>一起交流的伙伴</p></div><span class="online-count">在线</span></div>
            <iframe class="users-frame" src="${pageContext.request.contextPath}/msgs.jsp#users" title="当前在线用户"></iframe>
            <a class="logout-link" href="${pageContext.request.contextPath}/logoutAction">退出登录 <span aria-hidden="true">↗</span></a>
        </aside>
    </section>
    <footer class="chat-footer">请保持友善，让交流更轻松。</footer>
</main>
</body>
</html>
