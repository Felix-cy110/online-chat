<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ page import="cn.onlinechat.model.ChatMessage,cn.onlinechat.model.Customer,cn.onlinechat.service.ChatRoom,cn.onlinechat.web.AppContextListener,java.time.ZoneId,java.time.format.DateTimeFormatter,java.util.List" %>
<%@ include file="/WEB-INF/html.jspf" %>
<%@ page import="cn.onlinechat.dao.MemberDirectory,cn.onlinechat.service.MessagePager,java.util.regex.Pattern" %>
<%
    response.setHeader("Cache-Control", "no-store, no-cache, must-revalidate");
    if ("members".equals(request.getParameter("view"))) {
        List<Customer> members = MemberDirectory.list(application.getRealPath("/WEB-INF/data/school.mdb"));
%>
<div role="option" data-name="全体成员">全体成员</div>
<%      for (Customer member : members) { %>
<div role="option" data-name="<%= escape(member.getName()) %>">
    <%= escape(member.getName()) %> <small><%= escape(member.getAccount()) %></small>
</div>
<%      }
        return;
    }
    ChatRoom room = (ChatRoom) application.getAttribute(AppContextListener.CHAT_ROOM);
    boolean usersView = "users".equals(request.getParameter("view"));
    if (usersView) response.setHeader("Refresh", "10");
    String before = request.getParameter("before");
    String after = request.getParameter("after");
    boolean fragment = !usersView && (before != null || after != null);
    if (!fragment) {
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <link rel="stylesheet" href="${pageContext.request.contextPath}/assets/style.css?v=pages1">
    <title>聊天信息</title>
</head>
<body class="frame-page">
<% }
   if (usersView) {
    List<Customer> users = room.getOnlineUsers(); %>
<section id="users" aria-label="在线用户">
    <p class="user-total"><%= users.size() %> 人在线</p>
    <% for (Customer user : users) { %>
    <div class="online-user">
        <button type="button" class="mention-user" title="点击 @ 该成员"><%= escape(user.getName()) %></button>
        <% if (!user.getName().equals(user.getAccount())) { %>
        <small><%= escape(user.getAccount()) %></small>
        <% } %>
    </div>
    <% } %>
</section>
<% } else { %>
<jsp:useBean id="messagePager" class="cn.onlinechat.service.MessagePager" scope="application" />
<%
    MessagePager.Page batch;
    try {
        batch = messagePager.read(room, before, after);
    } catch (IllegalArgumentException invalidCursor) {
        response.sendError(400, "无效的消息游标");
        return;
    }
    long messageId = batch.firstId;
    Customer viewer = (Customer) session.getAttribute("customer");
    String myName = Pattern.quote(escape(viewer.getName()));
    Pattern mention = Pattern.compile("(?<!\\S)@(?:全体成员|" + myName + ")(?=\\s|$)");
    DateTimeFormatter timeFormat = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault()); %>
<% if (!fragment) { %>
<button type="button" id="older" class="history-control" <%= batch.firstId > batch.oldestId ? "" : "hidden" %>>向上滚动或点击加载更早消息</button>
<% } %>
<section id="messages" aria-label="聊天消息" data-oldest="<%= batch.oldestId %>" data-newer="<%= batch.hasNewer %>">
    <% if (!fragment && batch.messages.isEmpty()) { %><p class="empty-state">暂无聊天消息</p><% } %>
    <% for (ChatMessage message : batch.messages) {
        String text = escape(message.getText());
        if (!message.isSystem()) text = mention.matcher(text).replaceAll("<mark>$0</mark>");
    %>
    <article data-id="<%= messageId++ %>" class="message-row<%= message.isSystem() ? " system-message" : "" %>">
        <time><%= timeFormat.format(message.getSentAt()) %></time>
        <div>
            <% if (!message.isSystem()) { %><button type="button" class="mention-user" title="点击 @ 该成员"><%= escape(message.getSender()) %></button>：<% } %><span><%= text %></span>
        </div>
    </article>
    <% } %>
</section>
<% if (fragment) return; %>
<button type="button" id="latest" class="history-control" hidden></button>
<script src="${pageContext.request.contextPath}/assets/history.js"></script>
<% } %>
<script>
    document.addEventListener('click', function (event) {
        const user = event.target.closest('.mention-user');
        if (user && window.parent.addMention) window.parent.addMention(user.textContent);
    });
</script>
</body>
</html>
