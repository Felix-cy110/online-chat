<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ page import="cn.onlinechat.model.ChatMessage,cn.onlinechat.model.Customer,cn.onlinechat.service.ChatRoom,cn.onlinechat.web.AppContextListener,java.time.ZoneId,java.time.format.DateTimeFormatter,java.util.List" %>
<%
    ChatRoom room = (ChatRoom) application.getAttribute(AppContextListener.CHAT_ROOM);
    List<ChatMessage> messages = room.getMessages();
    List<Customer> users = room.getOnlineUsers();
    DateTimeFormatter timeFormat = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());
    String view = request.getParameter("view");
    response.setHeader("Refresh", "10");
    response.setHeader("Cache-Control", "no-store, no-cache, must-revalidate");
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head><meta charset="UTF-8"><link rel="stylesheet" href="${pageContext.request.contextPath}/assets/style.css?v=20261223"><title>聊天信息</title></head>
<body class="frame-page">
<% if (!"users".equals(view)) { %><section id="messages" class="message-list" aria-label="聊天消息">
    <% if (messages.isEmpty()) { %><p class="empty-state">还没有消息，来打个招呼吧。</p><% } %>
    <% for (ChatMessage message : messages) { %>
    <article class="message-row <%= message.isSystem() ? "system-message" : "" %>">
        <time><%= timeFormat.format(message.getSentAt()) %></time>
        <div><strong><%= escape(message.getSender()) %></strong><span><%= escape(message.getText()) %></span></div>
    </article>
    <% } %>
</section><% } %>
<% if ("users".equals(view)) { %><section id="users" class="user-list" aria-label="在线用户">
    <p class="user-total"><%= users.size() %> 位在线</p>
    <% for (Customer user : users) { %>
    <div class="online-user"><span class="avatar small"><%= escape(user.getName().substring(0, 1)) %></span><div><strong><%= escape(user.getName()) %></strong><small><%= escape(user.getAccount()) %></small></div><i></i></div>
    <% } %>
</section><% } %>
<%!
    private String escape(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }
%>
</body>
</html>
