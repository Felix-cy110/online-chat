<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ page import="cn.onlinechat.model.Customer" %>
<%@ include file="/WEB-INF/html.jspf" %>
<%
    Customer customer = (Customer) session.getAttribute("customer");
    if (customer == null) { response.sendRedirect(request.getContextPath() + "/loginForm.jsp"); return; }
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>聊天室 · 在线交流系统</title>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/assets/style.css?v=mentions1">
    <script defer src="${pageContext.request.contextPath}/assets/mentions.js"></script>
</head>
<body class="chat-page">
<main class="chat-shell">
    <header class="chat-header">
        <h1>在线交流系统</h1>
        <span>欢迎，<%= escape(customer.getName()) %></span>
        <a href="${pageContext.request.contextPath}/logoutAction">退出登录</a>
    </header>
    <div class="chat-layout">
        <section class="conversation-panel">
            <h2>聊天消息<small>上滑查看历史消息 · 每 10 秒更新</small></h2>
            <iframe src="${pageContext.request.contextPath}/msgs.jsp?view=messages" title="聊天消息"></iframe>
        </section>
        <aside class="online-panel">
            <h2>当前在线</h2>
            <iframe src="${pageContext.request.contextPath}/msgs.jsp?view=users" title="当前在线用户"></iframe>
        </aside>
        <form class="composer" action="${pageContext.request.contextPath}/chatAction" method="post">
            <div class="message-input">
                <div id="mentions" role="listbox" aria-label="选择要提及的成员" hidden></div>
                <input aria-label="输入聊天信息" name="msg" maxlength="500" placeholder="输入消息，@ 提及成员，回车发送"
                       role="combobox" aria-autocomplete="list" aria-controls="mentions" aria-expanded="false"
                       autocomplete="off" required autofocus>
            </div>
            <button type="submit">发送</button>
        </form>
    </div>
</main>
</body>
</html>
