<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ page import="cn.onlinechat.model.Customer,cn.onlinechat.model.DmConversation,cn.onlinechat.model.Room,cn.onlinechat.model.RoomRequest,java.net.URLEncoder,java.util.Collections,java.util.List,java.util.Map,java.util.Set" %>
<%@ include file="/WEB-INF/html.jspf" %>
<%@ include file="/WEB-INF/avatar.jspf" %>
<%
    Customer viewer = (Customer) session.getAttribute("customer");
    String currentRoom = (String) request.getAttribute("currentRoom");
    if (currentRoom == null) currentRoom = Room.PUBLIC_NO;
    Room currentRoomObj = (Room) request.getAttribute("currentRoomObj");
    @SuppressWarnings("unchecked")
    List<DmConversation> myDms = (List<DmConversation>) request.getAttribute("myDms");
    if (myDms == null) myDms = Collections.emptyList();
    @SuppressWarnings("unchecked")
    Set<String> onlineAccounts = (Set<String>) request.getAttribute("onlineAccounts");
    if (onlineAccounts == null) onlineAccounts = Collections.emptySet();
    @SuppressWarnings("unchecked")
    List<Room> myRooms = (List<Room>) request.getAttribute("myRooms");
    if (myRooms == null) myRooms = Collections.emptyList();
    @SuppressWarnings("unchecked")
    Map<String, Integer> roomUnreadCounts = (Map<String, Integer>) request.getAttribute("roomUnreadCounts");
    if (roomUnreadCounts == null) roomUnreadCounts = Collections.emptyMap();
    @SuppressWarnings("unchecked")
    Map<String, Integer> pendingCounts = (Map<String, Integer>) request.getAttribute("pendingCounts");
    if (pendingCounts == null) pendingCounts = Collections.emptyMap();
    @SuppressWarnings("unchecked")
    List<RoomRequest> myApplications = (List<RoomRequest>) request.getAttribute("myApplications");
    if (myApplications == null) myApplications = Collections.emptyList();

    Integer rawPublicUnread = roomUnreadCounts.get(Room.PUBLIC_NO);
    int publicUnread = Room.PUBLIC_NO.equals(currentRoom) || rawPublicUnread == null ? 0 : rawPublicUnread;
    int totalUnread = publicUnread;
    for (DmConversation dm : myDms) {
        if (!dm.dmNo.equals(currentRoom) && dm.unreadCount > 0) totalUnread += dm.unreadCount;
    }
    for (Room item : myRooms) {
        if (!item.roomNo.equals(currentRoom)) {
            Integer c = roomUnreadCounts.get(item.roomNo);
            if (c != null && c > 0) totalUnread += c;
        }
    }
    String ctx = request.getContextPath();
%>
<div class="sidebar-summary" hidden data-total-unread="<%= totalUnread %>"></div>
<% if (currentRoomObj != null && currentRoomObj.isCustomRoom()) { %>
<div class="rooms-meta" hidden
     data-room-no="<%= escape(currentRoomObj.roomNo) %>"
     data-room-type="room"
     data-room-name="<%= escape(currentRoomObj.name) %>"
     data-room-desc="<%= escape(currentRoomObj.description) %>"
     data-room-announcement="<%= escape(currentRoomObj.announcement) %>"></div>
<% } else if (currentRoomObj != null && currentRoomObj.isDm()) { %>
<div class="rooms-meta" hidden
     data-room-no="<%= escape(currentRoomObj.roomNo) %>"
     data-room-type="dm"
     data-room-name="<%= escape(currentRoomObj.name) %>"
     data-peer-online="<%= onlineAccounts.contains(currentRoomObj.peerAccount) %>"></div>
<% } %>
<section class="rooms-group" aria-label="公共空间">
    <h2 class="rooms-heading">公共空间</h2>
    <a class="room-item<%= Room.PUBLIC_NO.equals(currentRoom) ? " active" : "" %>" href="<%= ctx %>/chatForm.jsp?room=public">
        <span class="room-avatar public-room" aria-hidden="true">公</span>
        <span class="room-meta">
            <strong>公共聊天室</strong>
            <small>全体注册成员</small>
        </span>
        <% if (publicUnread > 0) { %><span class="unread-badge" title="<%= publicUnread %> 条未读消息"><%= publicUnread > 99 ? "99+" : publicUnread %></span><% } %>
    </a>
</section>
<section class="rooms-group" aria-label="私聊">
    <h2 class="rooms-heading">私聊 <span><%= myDms.size() %></span></h2>
    <% if (myDms.isEmpty()) { %>
    <p class="rooms-empty">暂无私聊，可点上方发起或点击成员</p>
    <% } else {
        for (DmConversation dm : myDms) {
            boolean isActive = dm.dmNo.equals(currentRoom);
            boolean peerOnline = onlineAccounts.contains(dm.peerAccount);
            Customer peer = new Customer(dm.peerAccount, dm.peerName);
            String preview = dm.lastMsgBody.replace('\r', ' ').replace('\n', ' ').trim();
            String subText = preview.isEmpty() ? (peerOnline ? "在线" : "离线") : preview;
            String href = ctx + "/chatForm.jsp?room=" + URLEncoder.encode(dm.dmNo, "UTF-8");
            String badgeText = dm.unreadCount > 99 ? "99+" : String.valueOf(dm.unreadCount);
    %>
    <a class="room-item dm-item<%= isActive ? " active" : "" %>" href="<%= href %>" title="与 <%= escape(dm.peerName) %>（<%= escape(dm.peerAccount) %>）私聊">
        <span class="dm-avatar-wrap<%= peerOnline ? " is-online" : "" %>"><%= avatar(peer) %></span>
        <span class="room-meta">
            <strong><%= escape(dm.peerName) %></strong>
            <small><%= escape(subText) %></small>
        </span>
        <% if (!isActive && dm.unreadCount > 0) { %><span class="unread-badge" title="<%= dm.unreadCount %> 条未读私聊"><%= badgeText %></span><% } %>
    </a>
    <% } } %>
</section>
<section class="rooms-group" aria-label="我的房间">
    <h2 class="rooms-heading">我的房间 <span><%= myRooms.size() %></span></h2>
    <% if (myRooms.isEmpty()) { %>
    <p class="rooms-empty">暂无房间，点击上方创建或加入</p>
    <% } else {
        for (Room item : myRooms) {
            boolean isActive = item.roomNo.equals(currentRoom);
            boolean isOwner = viewer != null && item.isOwner(viewer.getAccount());
            Integer count = pendingCounts.get(item.roomNo);
            int pending = count == null ? 0 : count;
            Integer rawUnread = roomUnreadCounts.get(item.roomNo);
            int unread = isActive || rawUnread == null ? 0 : rawUnread;
            String href = ctx + "/chatForm.jsp?room=" + URLEncoder.encode(item.roomNo, "UTF-8");
    %>
    <a class="room-item<%= isActive ? " active" : "" %>" href="<%= href %>"
       <% if (isOwner) { %>data-owner="true"
       data-room-no="<%= escape(item.roomNo) %>"
       data-room-name="<%= escape(item.name) %>"
       data-room-desc="<%= escape(item.description) %>"
       data-room-announcement="<%= escape(item.announcement) %>"
       title="房间号：<%= escape(item.roomNo) %>（双击编辑房间信息）"<% } else { %>title="房间号：<%= escape(item.roomNo) %>"<% } %>>
        <span class="room-avatar" aria-hidden="true"><%= escape(item.name.substring(0, item.name.offsetByCodePoints(0, Math.min(1, item.name.codePointCount(0, item.name.length()))))) %></span>
        <span class="room-meta">
            <strong><%= escape(item.name) %></strong>
            <small>#<%= escape(item.roomNo) %><% if (isOwner) { %><em class="tag-owner">房主</em><% } %></small>
        </span>
        <% if (unread > 0 || (isOwner && pending > 0)) { %>
        <span class="room-badges">
            <% if (isOwner && pending > 0) { %><span class="pending-badge" title="有 <%= pending %> 条待审批申请">审 <%= pending %></span><% } %>
            <% if (unread > 0) { %><span class="unread-badge" title="<%= unread %> 条未读消息"><%= unread > 99 ? "99+" : unread %></span><% } %>
        </span>
        <% } %>
    </a>
    <% } } %>
</section>
<% if (!myApplications.isEmpty()) { %>
<section class="rooms-group" aria-label="加入申请">
    <h2 class="rooms-heading">加入申请 <span><%= myApplications.size() %></span></h2>
    <% for (RoomRequest app : myApplications) {
        boolean rejected = RoomRequest.STATUS_REJECTED.equals(app.status);
    %>
    <div class="room-application<%= rejected ? " rejected" : "" %>">
        <div class="room-meta">
            <strong><%= escape(app.roomName) %></strong>
            <small>#<%= escape(app.roomNo) %> · <%= rejected ? "已被拒绝" : "等待房主同意" %></small>
        </div>
        <button type="button" class="link-btn" data-cancel-room="<%= escape(app.roomNo) %>"><%= rejected ? "清除" : "取消" %></button>
    </div>
    <% } %>
</section>
<% } %>
