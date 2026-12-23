<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ page import="cn.onlinechat.model.ChatMessage,cn.onlinechat.model.Customer,cn.onlinechat.service.ChatRoom,cn.onlinechat.web.AppContextListener,java.time.ZoneId,java.time.format.DateTimeFormatter,java.util.List" %>
<%@ include file="/WEB-INF/html.jspf" %>
<%@ include file="/WEB-INF/avatar.jspf" %>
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
    Customer viewer = (Customer) session.getAttribute("customer");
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
    <link rel="stylesheet" href="${pageContext.request.contextPath}/assets/style.css?v=room1">
    <title>聊天信息</title>
</head>
<body class="frame-page <%= usersView ? "members-view" : "messages-view" %>">
<% }
   if (usersView) {
    List<Customer> users = room.getOnlineUsers(); %>
<section id="users" aria-label="在线用户">
    <h2 class="user-total">在线成员 <span><%= users.size() %></span></h2>
    <% for (Customer user : users) { %>
    <button type="button" class="online-user mention-user" data-name="<%= escape(user.getName()) %>" title="点击 @ 该成员">
        <%= avatar(user) %>
        <span class="member-info">
            <span><%= escape(user.getName()) %><% if (viewer.getAccount().equals(user.getAccount())) { %><em>我</em><% } %></span>
            <% if (!user.getName().equals(user.getAccount())) { %><small><%= escape(user.getAccount()) %></small><% } %>
        </span>
    </button>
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
    String myName = Pattern.quote(escape(viewer.getName()));
    Pattern mention = Pattern.compile("(?<!\\S)@(?:全体成员|" + myName + ")(?=\\s|$)");
    DateTimeFormatter timeFormat = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());
    DateTimeFormatter dateFormat = DateTimeFormatter.ofPattern("M月d日").withZone(ZoneId.systemDefault()); %>
<% if (!fragment) { %>
<button type="button" id="older" class="history-control" <%= batch.firstId > batch.oldestId ? "" : "hidden" %>>向上滚动或点击加载更早消息</button>
<% } %>
<section id="messages" aria-label="聊天消息" data-oldest="<%= batch.oldestId %>" data-newer="<%= batch.hasNewer %>">
    <% if (!fragment && batch.messages.isEmpty()) { %><p class="empty-state">暂无聊天消息</p><% } %>
    <% for (ChatMessage message : batch.messages) {
        String time = timeFormat.format(message.getSentAt());
        String day = dateFormat.format(message.getSentAt());
        if (message.isSystem()) {
    %>
    <article class="system-message" data-id="<%= messageId++ %>" data-day="<%= day %>" title="<%= time %>"><%= escape(message.getText()) %></article>
    <%  } else {
        Customer sender = message.getSender();
        boolean mine = viewer.getAccount().equals(sender.getAccount());
        String name = escape(sender.getName());
        String text = mention.matcher(escape(message.getText())).replaceAll("<mark>$0</mark>");
    %>
    <article class="message-row<%= mine ? " mine" : "" %>" data-id="<%= messageId++ %>" data-day="<%= day %>"
             data-sender="<%= escape(sender.getAccount()) %>" data-sent="<%= message.getSentAt().getEpochSecond() %>">
        <div class="sender">
            <button type="button" class="mention-user" data-name="<%= name %>" title="点击 @ 该成员"><%= avatar(sender) %><%= name %></button>
            <time><%= time %></time>
        </div>
        <div class="bubble" title="<%= name %> · <%= time %>"><%= text %></div>
    </article>
    <% } } %>
</section>
<% if (fragment) return; %>
<button type="button" id="latest" class="history-control" hidden></button>
<script src="${pageContext.request.contextPath}/assets/history.js?v=room1"></script>
<% } %>
<script>
    document.addEventListener('click', function (event) {
        const user = event.target.closest('.mention-user');
        if (user && window.parent.addMention) window.parent.addMention(user.dataset.name);
    });
</script>
</body>
</html>
