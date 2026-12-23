<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ page import="cn.onlinechat.model.ChatMessage,cn.onlinechat.model.Customer,cn.onlinechat.service.ChatRoom,cn.onlinechat.web.AppContextListener,java.time.ZoneId,java.time.format.DateTimeFormatter,java.util.List" %>
<%@ include file="/WEB-INF/html.jspf" %>
<%
    ChatRoom room = (ChatRoom) application.getAttribute(AppContextListener.CHAT_ROOM);
    response.setHeader("Refresh", "10");
    response.setHeader("Cache-Control", "no-store, no-cache, must-revalidate");
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <link rel="stylesheet" href="${pageContext.request.contextPath}/assets/style.css?v=campus1">
    <title>聊天信息</title>
</head>
<body class="frame-page">
<% if ("users".equals(request.getParameter("view"))) {
    List<Customer> users = room.getOnlineUsers(); %>
<section id="users" aria-label="在线用户">
    <p class="user-total"><%= users.size() %> 人在线</p>
    <% for (Customer user : users) { %>
    <div class="online-user">
        <strong><%= escape(user.getName()) %></strong>
        <% if (!user.getName().equals(user.getAccount())) { %>
        <small><%= escape(user.getAccount()) %></small>
        <% } %>
    </div>
    <% } %>
</section>
<% } else {
    List<ChatMessage> messages = room.getMessages();
    DateTimeFormatter timeFormat = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault()); %>
<section id="messages" aria-label="聊天消息">
    <% if (messages.isEmpty()) { %><p class="empty-state">暂无聊天消息</p><% } %>
    <% for (ChatMessage message : messages) { %>
    <article class="message-row<%= message.isSystem() ? " system-message" : "" %>">
        <time><%= timeFormat.format(message.getSentAt()) %></time>
        <div><% if (!message.isSystem()) { %><strong><%= escape(message.getSender()) %>：</strong><% } %><span><%= escape(message.getText()) %></span></div>
    </article>
    <% } %>
</section>
<script>window.scrollTo(0, document.body.scrollHeight);</script>
<% } %>
</body>
</html>
