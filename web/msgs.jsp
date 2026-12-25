<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ page import="cn.onlinechat.model.ChatMessage,cn.onlinechat.model.Customer,cn.onlinechat.model.Room,cn.onlinechat.model.RoomRequest,cn.onlinechat.service.ChatRoom,cn.onlinechat.web.AppContextListener,java.time.ZoneId,java.time.format.DateTimeFormatter,java.util.List" %>
<%@ include file="/WEB-INF/html.jspf" %>
<%@ include file="/WEB-INF/avatar.jspf" %>
<%@ page import="cn.onlinechat.dao.CustomerDao,cn.onlinechat.dao.MemberDirectory,cn.onlinechat.model.Profile,cn.onlinechat.service.MessagePager,java.util.ArrayList,java.util.regex.Pattern,java.util.Map,java.util.StringJoiner" %>
<%
    response.setHeader("Cache-Control", "no-store, no-cache, must-revalidate");
    String view = request.getParameter("view");
    String before = request.getParameter("before");
    String after = request.getParameter("after");
    boolean usersView = "users".equals(view);
    boolean fragment = !usersView && (before != null || after != null);
    ChatRoom room = (ChatRoom) application.getAttribute(AppContextListener.CHAT_ROOM);
    Customer viewer = (Customer) session.getAttribute("customer");
    if ("dmUsers".equals(view)) {
        List<Customer> all = MemberDirectory.list((String) application.getAttribute(AppContextListener.DATABASE_PATH));
        List<Customer> onlineList = new ArrayList<>();
        List<Customer> offlineList = new ArrayList<>();
        for (Customer member : all) {
            if (viewer.getAccount().equals(member.getAccount())) continue;
            if (room.isAccountOnline(member.getAccount())) onlineList.add(member);
            else offlineList.add(member);
        }
        List<Customer> ordered = new ArrayList<>(onlineList.size() + offlineList.size());
        ordered.addAll(onlineList);
        ordered.addAll(offlineList);
        if (ordered.isEmpty()) {
%>
<p class="dm-picker-empty">暂无其他注册成员</p>
<%      } else {
            for (Customer member : ordered) {
                boolean online = room.isAccountOnline(member.getAccount());
                String searchKey = (member.getName() + " " + member.getAccount()).toLowerCase();
%>
<button type="button" class="dm-picker-item" role="listitem" data-dm-account="<%= escape(member.getAccount()) %>" data-search="<%= escape(searchKey) %>">
    <span class="dm-avatar-wrap<%= online ? " is-online" : "" %>"><%= avatar(member) %></span>
    <span class="dm-picker-meta">
        <strong><%= escape(member.getName()) %></strong>
        <small><%= escape(member.getAccount()) %></small>
    </span>
    <span class="dm-status <%= online ? "online" : "offline" %>"><%= online ? "在线" : "离线" %></span>
</button>
<%          }
        }
        return;
    }
    String roomNo = ChatRoom.normalizeRoomNo(request.getParameter("room"));
    ChatRoom.AccessResult access = room.checkAccess(roomNo, viewer.getAccount());
    if (!access.allowed) {
        session.setAttribute("roomNotice", access.message);
        String homeUrl = request.getContextPath() + "/chatForm.jsp";
        if ("members".equals(view) || "likes".equals(view) || fragment) {
            response.setHeader("X-Room-Redirect", homeUrl);
            response.sendError(access.httpStatus);
            return;
        }
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head><meta charset="UTF-8"><title>正在返回聊天室</title></head>
<body>
<script>window.top.location.replace('<%= escape(homeUrl) %>');</script>
<noscript><a href="<%= escape(homeUrl) %>" target="_top">返回公共聊天室</a></noscript>
</body>
</html>
<%
        return;
    }
    Room currentRoom = access.room;
    if ("members".equals(view)) {
        List<Customer> members = currentRoom.isPublic()
                ? MemberDirectory.list((String) application.getAttribute(AppContextListener.DATABASE_PATH))
                : room.getRoomMembers(roomNo);
        if (!currentRoom.isDm()) {
%>
<div role="option" data-name="全体成员">全体成员</div>
<%      }
        for (Customer member : members) {
            if (currentRoom.isDm() && viewer.getAccount().equals(member.getAccount())) continue; %>
<div role="option" data-name="<%= escape(member.getName()) %>">
    <%= escape(member.getName()) %> <small><%= escape(member.getAccount()) %></small>
</div>
<%      }
        return;
    }
    if ("likes".equals(view)) {
        int first, last;
        try {
            first = Integer.parseInt(request.getParameter("first"));
            last = Integer.parseInt(request.getParameter("last"));
            if (first <= 0 || first > last) throw new IllegalArgumentException();
        } catch (IllegalArgumentException invalid) {
            response.sendError(400);
            return;
        }
%>
<section id="likes" data-version="<%= room.getLikeVersion(roomNo) %>">
    <% for (Map.Entry<Integer, List<Customer>> entry : room.likes(roomNo, first, last).entrySet()) {
        StringJoiner names = new StringJoiner("、");
        boolean liked = false;
        for (Customer member : entry.getValue()) {
            names.add(member.getName());
            if (viewer.getAccount().equals(member.getAccount())) liked = true;
        }
    %>
    <span data-id="<%= entry.getKey() %>" data-liked="<%= liked %>"><%= escape(names.toString()) %></span>
    <% } %>
    <% for (Map.Entry<Integer, Customer> entry : room.recalls(roomNo, first, last).entrySet()) {
        Customer recalledSender = entry.getValue();
        boolean mine = viewer.getAccount().equals(recalledSender.getAccount());
        String recalledText = mine ? "你撤回了一条消息" : recalledSender.getName() + " 撤回了一条消息";
    %>
    <span class="recalled-sync" data-id="<%= entry.getKey() %>" data-text="<%= escape(recalledText) %>"></span>
    <% } %>
</section>
<%      return;
    }
    if (usersView) response.setHeader("Refresh", "10");
    if (!fragment) {
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <link rel="stylesheet" href="${pageContext.request.contextPath}/assets/style.css?v=search1">
    <title>聊天信息</title>
</head>
<body class="frame-page <%= usersView ? "members-view" : "messages-view" %>">
<% }
   if (usersView) {
    if (currentRoom.isDm()) {
        CustomerDao customerDao = (CustomerDao) application.getAttribute(AppContextListener.CUSTOMER_DAO);
        Profile peerProfile = customerDao.profile(currentRoom.peerAccount);
        boolean peerOnline = room.isAccountOnline(currentRoom.peerAccount);
        Customer peer = new Customer(currentRoom.peerAccount, peerProfile == null ? currentRoom.name : peerProfile.name); %>
<section id="users" class="dm-peer-panel" aria-label="对方资料">
    <h2 class="user-total">对方资料</h2>
    <div class="dm-peer-card">
        <span class="dm-peer-avatar<%= peerOnline ? " is-online" : "" %>"><%= avatar(peer) %></span>
        <h3><%= escape(peer.getName()) %></h3>
        <span class="dm-status <%= peerOnline ? "online" : "offline" %>"><%= peerOnline ? "在线" : "离线" %></span>
        <p class="dm-peer-bio"><%= peerProfile == null || peerProfile.bio.isEmpty() ? "暂无个人简介" : escape(peerProfile.bio) %></p>
        <dl>
            <div><dt>账号</dt><dd><%= escape(peer.getAccount()) %></dd></div>
            <% if (peerProfile != null && !peerProfile.department.isEmpty()) { %><div><dt>部门</dt><dd><%= escape(peerProfile.department) %></dd></div><% } %>
            <% if (peerProfile != null && !peerProfile.phone.isEmpty()) { %><div><dt>手机号</dt><dd><%= escape(peerProfile.phone) %></dd></div><% } %>
            <% if (peerProfile != null && !peerProfile.email.isEmpty()) { %><div><dt>邮箱</dt><dd><%= escape(peerProfile.email) %></dd></div><% } %>
        </dl>
    </div>
</section>
<%  } else if (currentRoom.isPublic()) {
        List<Customer> users = room.getOnlineUsers(); %>
<section id="users" aria-label="在线用户">
    <h2 class="user-total">在线成员 <span><%= users.size() %></span></h2>
    <% for (Customer user : users) {
        boolean isSelf = viewer.getAccount().equals(user.getAccount()); %>
    <div class="online-user">
        <%= profileTrigger(user) %>
        <span class="member-info">
            <button type="button" class="mention-user" data-name="<%= escape(user.getName()) %>" title="点击 @ 该成员"><%= escape(user.getName()) %></button><% if (isSelf) { %><em>我</em><% } %>
            <% if (!user.getName().equals(user.getAccount())) { %><small><%= escape(user.getAccount()) %></small><% } %>
        </span>
        <% if (!isSelf) { %>
        <span class="member-actions">
            <button type="button" class="dm-quick-btn" data-dm-account="<%= escape(user.getAccount()) %>" title="发起私聊">私聊</button>
        </span>
        <% } %>
    </div>
    <% } %>
</section>
<%  } else {
        boolean isOwner = currentRoom.isOwner(viewer.getAccount());
        List<RoomRequest> pending = isOwner ? room.listPendingRequestsForRoom(roomNo, viewer.getAccount()) : java.util.Collections.emptyList();
        List<Customer> onlineMembers = room.getOnlineRoomMembers(roomNo);
        List<Customer> offlineMembers = room.getOfflineRoomMembers(roomNo); %>
<section id="users" aria-label="房间成员">
    <% if (isOwner && !pending.isEmpty()) { %>
    <div class="pending-section">
        <h2 class="user-total pending-total">入房申请 <span><%= pending.size() %></span></h2>
        <% for (RoomRequest req : pending) {
            Customer applicant = new Customer(req.account, req.name); %>
        <div class="pending-request">
            <%= profileTrigger(applicant) %>
            <span class="member-info">
                <strong><%= escape(req.name) %></strong>
                <small><%= escape(req.account) %></small>
            </span>
            <div class="request-actions">
                <button type="button" class="req-approve room-member-action" data-action="approve" data-account="<%= escape(req.account) %>" data-name="<%= escape(req.name) %>">同意</button>
                <button type="button" class="req-reject room-member-action" data-action="reject" data-account="<%= escape(req.account) %>" data-name="<%= escape(req.name) %>">拒绝</button>
            </div>
        </div>
        <% } %>
    </div>
    <% } %>
    <h2 class="user-total">在线成员 <span><%= onlineMembers.size() %></span></h2>
    <% for (Customer user : onlineMembers) {
        boolean memberIsOwner = currentRoom.isOwner(user.getAccount());
        boolean isSelf = viewer.getAccount().equals(user.getAccount()); %>
    <div class="online-user">
        <%= profileTrigger(user) %>
        <span class="member-info">
            <button type="button" class="mention-user" data-name="<%= escape(user.getName()) %>" title="点击 @ 该成员"><%= escape(user.getName()) %></button><% if (memberIsOwner) { %><em class="tag-owner">房主</em><% } %><% if (isSelf) { %><em>我</em><% } %>
            <% if (!user.getName().equals(user.getAccount())) { %><small><%= escape(user.getAccount()) %></small><% } %>
        </span>
        <% if (!isSelf || (isOwner && !memberIsOwner)) { %>
        <span class="member-actions">
            <% if (!isSelf) { %><button type="button" class="dm-quick-btn" data-dm-account="<%= escape(user.getAccount()) %>" title="发起私聊">私聊</button><% } %>
            <% if (isOwner && !memberIsOwner) { %><button type="button" class="kick-btn room-member-action" data-action="kick" data-account="<%= escape(user.getAccount()) %>" data-name="<%= escape(user.getName()) %>">踢出</button><% } %>
        </span>
        <% } %>
    </div>
    <% } %>
    <% if (!offlineMembers.isEmpty()) { %>
    <h2 class="user-total offline-total">离线成员 <span><%= offlineMembers.size() %></span></h2>
    <% for (Customer user : offlineMembers) {
        boolean memberIsOwner = currentRoom.isOwner(user.getAccount());
        boolean isSelf = viewer.getAccount().equals(user.getAccount()); %>
    <div class="online-user offline-user">
        <%= profileTrigger(user) %>
        <span class="member-info">
            <button type="button" class="mention-user" data-name="<%= escape(user.getName()) %>" title="点击 @ 该成员"><%= escape(user.getName()) %></button><% if (memberIsOwner) { %><em class="tag-owner">房主</em><% } %>
            <% if (!user.getName().equals(user.getAccount())) { %><small><%= escape(user.getAccount()) %></small><% } %>
        </span>
        <% if (!isSelf || (isOwner && !memberIsOwner)) { %>
        <span class="member-actions">
            <% if (!isSelf) { %><button type="button" class="dm-quick-btn" data-dm-account="<%= escape(user.getAccount()) %>" title="发起私聊">私聊</button><% } %>
            <% if (isOwner && !memberIsOwner) { %><button type="button" class="kick-btn room-member-action" data-action="kick" data-account="<%= escape(user.getAccount()) %>" data-name="<%= escape(user.getName()) %>">踢出</button><% } %>
        </span>
        <% } %>
    </div>
    <% } } %>
</section>
<% } } else { %>
<%
    MessagePager.Page batch;
    Integer jumpId = null;
    String jumpParam = request.getParameter("jump");
    if (!fragment && jumpParam != null && !jumpParam.trim().isEmpty()) {
        try {
            int parsed = Integer.parseInt(jumpParam.trim());
            if (parsed > 0) jumpId = parsed;
        } catch (NumberFormatException ignored) { }
    }
    try {
        batch = jumpId != null
                ? room.readAround(roomNo, viewer.getAccount(), jumpId)
                : room.read(roomNo, viewer.getAccount(), before, after);
    } catch (IllegalArgumentException invalidCursor) {
        response.sendError(400, "无效的消息游标");
        return;
    }
    String myName = Pattern.quote(escape(viewer.getName()));
    Pattern mention = Pattern.compile(currentRoom.isDm()
            ? "(?<!\\S)@" + myName + "(?=\\s|$)"
            : "(?<!\\S)@(?:全体成员|" + myName + ")(?=\\s|$)");
    DateTimeFormatter timeFormat = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());
    DateTimeFormatter dateFormat = DateTimeFormatter.ofPattern("M月d日").withZone(ZoneId.systemDefault()); %>
<% if (!fragment) { %>
<button type="button" id="older" class="history-control" <%= batch.hasOlder ? "" : "hidden" %>>向上滚动或点击加载更早消息</button>
<% } %>
<section id="messages" aria-label="聊天消息" data-room="<%= escape(roomNo) %>" data-older="<%= batch.hasOlder %>"
         data-newer="<%= batch.hasNewer %>" data-latest="<%= batch.latestId %>" data-version="<%= room.getLikeVersion(roomNo) %>"<%= jumpId != null ? " data-jump=\"" + jumpId + "\"" : "" %>>
    <% if (!fragment && batch.messages.isEmpty()) { %><p class="empty-state">暂无聊天消息</p><% } %>
    <% for (ChatMessage message : batch.messages) {
        String time = timeFormat.format(message.getSentAt());
        String day = dateFormat.format(message.getSentAt());
        if (message.isSystem()) {
    %>
    <article class="system-message" data-id="<%= message.getId() %>" data-day="<%= day %>" title="<%= time %>"><%= escape(message.getText()) %></article>
    <%  } else if (message.isRecalled()) {
        Customer sender = message.getSender();
        boolean mine = viewer.getAccount().equals(sender.getAccount());
        String recalledText = mine ? "你撤回了一条消息" : sender.getName() + " 撤回了一条消息";
    %>
    <article class="recalled-message" data-id="<%= message.getId() %>" data-day="<%= day %>" title="<%= time %>">
        <span><%= escape(recalledText) %></span>
        <button type="button" class="recalled-delete delete-action" title="删除（仅自己不可见）" aria-label="删除">删除</button>
    </article>
    <%  } else {
        Customer sender = message.getSender();
        boolean mine = viewer.getAccount().equals(sender.getAccount());
        String name = escape(sender.getName());
        cn.onlinechat.model.Attachment file = message.getAttachment();
        String body = message.getText();
        if (file != null && body.startsWith(file.label())) body = body.substring(file.label().length()).trim();
        String copyText = body.isEmpty() && file != null ? file.name : body;
        String text = mention.matcher(escape(body)).replaceAll("<mark>$0</mark>");
    %>
    <article class="message-row<%= mine ? " mine" : "" %>" data-id="<%= message.getId() %>" data-day="<%= day %>"
             data-sender="<%= escape(sender.getAccount()) %>" data-sent="<%= message.getSentAt().getEpochSecond() %>">
        <div class="sender">
            <%= profileTrigger(sender) %>
            <% if (currentRoom.isDm()) { %>
            <span class="sender-name" data-name="<%= name %>"><%= name %></span>
            <% } else { %>
            <button type="button" class="mention-user" data-name="<%= name %>" title="点击 @ 该成员"><%= name %></button>
            <% } %>
            <time><%= time %></time>
        </div>
        <div class="bubble">
            <% ChatMessage.Quote quote = message.getQuote();
               if (quote != null) {
                   if (quote.recalled) { %>
            <div class="quoted-text recalled-quote" data-quote-id="<%= quote.id %>">原消息已撤回</div>
            <%     } else { %>
            <div class="quoted-text" data-quote-id="<%= quote.id %>" title="<%= escape(quote.text) %>"><%= escape(quote.name) %>：<%= escape(quote.text) %></div>
            <%     }
               } %>
            <% if (file != null) {
                String url = request.getContextPath() + "/attachment?id=" + message.getId();
                if (file.isImage()) { %>
            <button type="button" class="chat-image" data-url="<%= url %>" title="查看原图">
                <img loading="lazy" src="<%= url %>&amp;view=thumb" alt="<%= escape(file.name) %>">
            </button>
            <% } else { %>
            <a class="chat-file" href="<%= url %>" download="<%= escape(file.name) %>" title="<%= escape(file.name) %>">
                <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 2h9l5 5v15H5zM14 2v6h5M9 12h6M9 16h5"/></svg>
                <span><strong><%= escape(file.name) %></strong><small><%= file.displaySize() %></small></span>
                <span>下载</span>
            </a>
            <% } } %>
            <div class="bubble-text" <%= text.isEmpty() ? "hidden" : "" %> title="<%= name %> · <%= time %>"><% if (file != null) { %><span hidden><%= escape(file.label()) %><%= text.isEmpty() ? "" : "\n" %></span><% } %><%= text %></div>
            <button type="button" class="like-chip" hidden><span aria-hidden="true">👍</span><span class="like-names"></span></button>
            <div class="message-actions" role="group" aria-label="消息操作">
                <button class="like-action" type="button" title="点赞" aria-label="点赞" aria-pressed="false">
                    <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 10h3v11H3zM8 10c3-3 4-5 4-8 3 0 4 2 3 7h4a2 2 0 0 1 2 2.4l-1.6 7A3 3 0 0 1 16.5 21H8Z"/></svg>
                </button>
                <button class="reply-action" type="button" title="回复" aria-label="回复">
                    <svg viewBox="0 0 24 24" aria-hidden="true"><path fill-rule="evenodd" d="M4 4h16a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2h-5l-3 3-3-3H4a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2Zm2 6v2.4h2.4V10Zm4.8 0v2.4h2.4V10Zm4.8 0v2.4H18V10Z"/></svg>
                </button>
                <button class="copy-action" type="button" title="复制" aria-label="复制" data-copy="<%= escape(copyText) %>">
                    <svg viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="9" y="9" width="11" height="11" rx="2"/><path d="M5 15V6a2 2 0 0 1 2-2h9"/></svg>
                </button>
                <% if (mine) { %>
                <button class="recall-action" type="button" title="撤回" aria-label="撤回">
                    <svg viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M9 14 4 9l5-5"/><path d="M4 9h10a6 6 0 0 1 0 12h-3"/></svg>
                </button>
                <% } %>
                <button class="delete-action" type="button" title="删除（仅自己不可见）" aria-label="删除">
                    <svg viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M3 6h18"/><path d="M8 6V4h8v2"/><path d="M6 6l1 14h10l1-14"/><path d="M10 11v6M14 11v6"/></svg>
                </button>
            </div>
        </div>
    </article>
    <% } } %>
</section>
<% if (fragment) return; %>
<button type="button" id="newer" class="history-control" <%= batch.hasNewer ? "" : "hidden" %>>点击加载更晚消息</button>
<button type="button" id="latest" class="history-control" <%= batch.hasNewer ? "" : "hidden" %>><%= batch.hasNewer ? "回到最新消息 ↓" : "" %></button>
<script src="${pageContext.request.contextPath}/assets/history.js?v=search1"></script>
<% } %>
<script>
    document.addEventListener('keydown', function (event) {
        if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === 'k') {
            event.preventDefault();
            if (window.parent.openGlobalSearch) window.parent.openGlobalSearch();
        }
    });
    document.addEventListener('click', function (event) {
        const dmBtn = event.target.closest('[data-dm-account]');
        if (dmBtn && window.parent.startDirectChat) {
            window.parent.startDirectChat(dmBtn.dataset.dmAccount);
            return;
        }
        const image = event.target.closest('.chat-image');
        if (image && window.parent.viewImage) window.parent.viewImage(image.dataset.url, image.querySelector('img').alt);
        const user = event.target.closest('.mention-user');
        if (user && window.parent.addMention) window.parent.addMention(user.dataset.name);
        const roomAction = event.target.closest('.room-member-action');
        if (roomAction && window.parent.handleRoomMemberAction) {
            window.parent.handleRoomMemberAction(roomAction.dataset.action, roomAction.dataset.account, roomAction.dataset.name);
        }
    });
    ['dragover', 'drop'].forEach(function (type) {
        document.addEventListener(type, function (event) {
            if (window.parent.handleFileDrop) window.parent.handleFileDrop(event);
        });
    });
</script>
</body>
</html>
