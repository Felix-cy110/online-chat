<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ page import="cn.onlinechat.model.Customer,cn.onlinechat.model.ChatMessage,cn.onlinechat.model.Room,cn.onlinechat.service.ChatRoom,cn.onlinechat.web.AppContextListener,java.net.URLEncoder,java.util.UUID" %>
<%@ include file="/WEB-INF/html.jspf" %>
<%@ include file="/WEB-INF/avatar.jspf" %>
<%
    Customer customer = (Customer) session.getAttribute("customer");
    if (customer == null) { response.sendRedirect(request.getContextPath() + "/loginForm.jsp"); return; }
    ChatRoom chatRoom = (ChatRoom) application.getAttribute(AppContextListener.CHAT_ROOM);
    String roomNo = ChatRoom.normalizeRoomNo(request.getParameter("room"));
    ChatRoom.AccessResult access = chatRoom.checkAccess(roomNo, customer.getAccount());
    if (!access.allowed) {
        session.setAttribute("roomNotice", access.message);
        response.sendRedirect(request.getContextPath() + "/chatForm.jsp");
        return;
    }
    Room currentRoomObj = access.room;
    boolean isOwner = currentRoomObj.isOwner(customer.getAccount());
    session.setAttribute("activeRoom", roomNo);
    String roomToken = (String) session.getAttribute("roomToken");
    if (roomToken == null) {
        roomToken = UUID.randomUUID().toString();
        session.setAttribute("roomToken", roomToken);
    }
    String roomNotice = (String) session.getAttribute("roomNotice");
    if (roomNotice != null) {
        session.removeAttribute("roomNotice");
        if (request.getAttribute("error") == null && request.getAttribute("notice") == null) {
            request.setAttribute("notice", roomNotice);
        }
    }
    request.setAttribute("currentRoom", roomNo);
    request.setAttribute("myRooms", chatRoom.listUserRooms(customer.getAccount()));
    request.setAttribute("pendingCounts", chatRoom.pendingRequestCountsForOwner(customer.getAccount()));
    request.setAttribute("myApplications", chatRoom.listUserApplications(customer.getAccount()));
    String encodedRoom = URLEncoder.encode(roomNo, "UTF-8");
    ChatMessage.Quote quote = (ChatMessage.Quote) request.getAttribute("quote");
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title><%= escape(currentRoomObj.name) %> · 在线交流系统</title>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/assets/style.css?v=rooms1">
    <script defer src="${pageContext.request.contextPath}/assets/profile.js?v=rooms1"></script>
    <script defer src="${pageContext.request.contextPath}/assets/mentions.js?v=rooms1"></script>
    <script defer src="${pageContext.request.contextPath}/assets/attachments.js?v=rooms1"></script>
    <script defer src="${pageContext.request.contextPath}/assets/rooms.js?v=rooms1"></script>
</head>
<body class="chat-page" data-room="<%= escape(roomNo) %>" data-room-token="<%= escape(roomToken) %>">
<%@ include file="/WEB-INF/notice.jspf" %>
<main class="chat-shell">
    <header class="chat-header">
        <button type="button" id="toggle-rooms" aria-controls="rooms-panel" aria-expanded="true" title="收起房间列表" aria-label="房间列表">
            <svg viewBox="0 0 24 24" aria-hidden="true"><rect x="3" y="4" width="18" height="16" rx="3"/><path d="M9 4v16"/></svg>
        </button>
        <svg class="room-icon" viewBox="0 0 36 36" fill="none" aria-hidden="true">
            <rect width="36" height="36" rx="10" fill="#3370ff"/>
            <path d="M8 13a5 5 0 0 1 5-5h10a5 5 0 0 1 5 5v7a5 5 0 0 1-5 5h-6l-6 4v-4.4A5 5 0 0 1 8 20Z" fill="white"/>
            <path d="M13 14h10m-10 5h6" stroke="#3370ff" stroke-width="2" stroke-linecap="round"/>
        </svg>
        <h1><%= escape(currentRoomObj.name) %></h1>
        <% if (!currentRoomObj.isPublic()) { %>
        <button type="button" class="room-code" data-room="<%= escape(roomNo) %>" title="点击复制房间号">房间号 <%= escape(roomNo) %></button>
        <% if (isOwner) { %>
        <span class="owner-badge">房主</span>
        <button type="button" id="dissolve-room" class="danger-btn" data-room="<%= escape(roomNo) %>" data-name="<%= escape(currentRoomObj.name) %>">注销房间</button>
        <% } else { %>
        <button type="button" id="leave-room" class="ghost-btn" data-room="<%= escape(roomNo) %>" data-name="<%= escape(currentRoomObj.name) %>">退出房间</button>
        <% } } %>
        <button type="button" id="toggle-members" aria-controls="members-panel" aria-expanded="true" title="收起在线成员" aria-label="在线成员">
            <svg viewBox="0 0 24 24" aria-hidden="true"><rect x="3" y="4" width="18" height="16" rx="3"/><path d="M15 4v16"/></svg>
        </button>
        <a class="viewer" href="${pageContext.request.contextPath}/profileForm?room=<%= encodedRoom %>" title="编辑个人资料"><%= avatar(customer) %><span><%= escape(customer.getName()) %></span></a>
        <a href="${pageContext.request.contextPath}/logoutAction">
            <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M10 4H5a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h5m6-13 5 5-5 5M9 12h12"/></svg>退出登录
        </a>
    </header>
    <div class="chat-layout">
        <aside class="rooms-panel" id="rooms-panel" aria-label="房间列表">
            <div class="rooms-toolbar">
                <button type="button" id="open-create-room" class="room-tool-btn primary">创建房间</button>
                <button type="button" id="open-join-room" class="room-tool-btn">加入房间</button>
            </div>
            <div id="rooms-list">
                <jsp:include page="/WEB-INF/roomsSidebar.jsp" />
            </div>
        </aside>
        <div class="conversation-viewport">
            <iframe class="conversation-panel" src="${pageContext.request.contextPath}/msgs.jsp?view=messages&amp;room=<%= encodedRoom %>" title="聊天消息"></iframe>
        </div>
        <aside class="online-panel" id="members-panel" aria-label="在线成员">
            <iframe src="${pageContext.request.contextPath}/msgs.jsp?view=users&amp;room=<%= encodedRoom %>" title="当前在线用户"></iframe>
        </aside>
        <form class="composer" action="${pageContext.request.contextPath}/chatAction" method="post">
            <input type="hidden" name="room" value="<%= escape(roomNo) %>">
            <div id="attachments" aria-label="附件列表" hidden></div>
            <template id="file-card">
                <div class="upload-card">
                    <span class="upload-icon" aria-hidden="true">文</span>
                    <div><strong></strong><small></small><progress max="100" hidden></progress></div>
                    <button type="button" class="retry" hidden>重试</button>
                    <button type="button" class="remove" title="移除附件" aria-label="移除附件">×</button>
                </div>
            </template>
            <input type="hidden" name="replyTo" value="<%= quote == null ? "" : quote.id %>">
            <div id="reply-preview" <%= quote == null ? "hidden" : "" %>>
                <span aria-live="polite"><%= quote == null ? "" : "回复 " + escape(quote.name) + "：" + escape(quote.text) %></span>
                <button type="button" title="取消回复" aria-label="取消回复">×</button>
            </div>
            <div class="message-input">
                <div id="mentions" role="listbox" aria-label="选择要提及的成员" hidden></div>
                <textarea aria-label="输入聊天信息" name="msg" maxlength="500" placeholder="输入消息，使用 @ 提及成员，或粘贴图片和文件"
                          aria-autocomplete="list" aria-controls="mentions" aria-haspopup="listbox"
                          autocomplete="off" rows="2" required autofocus><%= escape((String) request.getAttribute("draft")) %></textarea>
            </div>
            <div class="composer-tools">
                <button type="button" id="mention-trigger" title="提及成员" aria-label="提及成员" aria-controls="mentions" aria-expanded="false">@</button>
                <input id="file-picker" type="file" multiple hidden>
                <button type="button" id="attach" title="添加图片或文件（单个不超过 1 GB）" aria-label="添加附件">
                    <svg viewBox="0 0 24 24" aria-hidden="true"><path d="m20 11-8.4 8.4a6 6 0 1 1-8.5-8.5l8.3-8.2a4 4 0 0 1 5.7 5.6l-8.4 8.4a2 2 0 1 1-2.8-2.8l7.6-7.6"/></svg>
                </button>
                <small>Enter 发送，Shift + Enter 换行</small>
                <button type="submit" class="send">发送
                    <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M21 3 10 14m11-11-7 18-4-7-7-4z"/></svg>
                </button>
            </div>
        </form>
    </div>
</main>
<dialog id="create-room-dialog" class="room-dialog" aria-labelledby="create-room-title">
    <h2 id="create-room-title">创建房间</h2>
    <p class="dialog-desc">创建者自动成为房主，可审批入房申请、踢出成员或注销房间。</p>
    <form action="${pageContext.request.contextPath}/roomAction" method="post">
        <input type="hidden" name="action" value="create">
        <input type="hidden" name="token" value="<%= escape(roomToken) %>">
        <input type="hidden" name="currentRoom" value="<%= escape(roomNo) %>">
        <label for="create-room-name">房间名称</label>
        <input id="create-room-name" name="name" maxlength="30" required placeholder="例如：课程讨论组">
        <label for="create-room-no">自定义房间号（选填）</label>
        <input id="create-room-no" name="roomNo" maxlength="12" pattern="[A-Za-z0-9]{4,12}" placeholder="留空自动生成 6 位数字">
        <div class="dialog-actions">
            <button type="button" class="secondary dialog-cancel">取消</button>
            <button type="submit">创建</button>
        </div>
    </form>
</dialog>
<dialog id="join-room-dialog" class="room-dialog" aria-labelledby="join-room-title">
    <h2 id="join-room-title">申请加入房间</h2>
    <p class="dialog-desc">输入房间号提交申请，房主同意后即可进入房间。</p>
    <form action="${pageContext.request.contextPath}/roomAction" method="post">
        <input type="hidden" name="action" value="apply">
        <input type="hidden" name="token" value="<%= escape(roomToken) %>">
        <input type="hidden" name="currentRoom" value="<%= escape(roomNo) %>">
        <label for="join-room-no">房间号</label>
        <input id="join-room-no" name="roomNo" maxlength="16" required placeholder="请输入房间号">
        <div class="dialog-actions">
            <button type="button" class="secondary dialog-cancel">取消</button>
            <button type="submit">提交申请</button>
        </div>
    </form>
</dialog>
<dialog id="confirm-dialog" class="room-dialog" aria-labelledby="confirm-title">
    <h2 id="confirm-title">确认操作</h2>
    <p id="confirm-message" class="dialog-desc"></p>
    <div class="dialog-actions">
        <button type="button" class="secondary" id="confirm-cancel">取消</button>
        <button type="button" id="confirm-ok">确定</button>
    </div>
</dialog>
<aside id="profile-card" role="dialog" aria-label="成员资料" tabindex="-1" hidden>
    <button class="profile-card-close" type="button" aria-label="关闭资料卡" title="关闭">×</button>
    <div id="profile-content" aria-live="polite"></div>
</aside>
<dialog id="image-viewer" aria-label="查看原图">
    <img alt="">
    <div><a download>下载原图</a><button type="button" autofocus>关闭</button></div>
</dialog>
<script>
    const preview = document.getElementById('reply-preview');
    const composer = document.querySelector('.composer');
    window.replyToMessage = function (id, name, text) {
        composer.elements.replyTo.value = id;
        preview.querySelector('span').textContent = id ? '回复 ' + name + '：' + text : '';
        preview.hidden = !id;
        composer.elements.msg.focus();
    };
    preview.querySelector('button').addEventListener('click', () => window.replyToMessage(''));
    composer.elements.msg.addEventListener('keydown', function (event) {
        if (event.key === 'Escape' && !event.isComposing && !preview.hidden && document.getElementById('mentions').hidden) {
            window.replyToMessage('');
        }
    });
    const toggle = document.getElementById('toggle-members');
    const panel = document.getElementById('members-panel');
    toggle.addEventListener('click', function () {
        panel.hidden = !panel.hidden;
        toggle.setAttribute('aria-expanded', String(!panel.hidden));
        toggle.title = panel.hidden ? '展开在线成员' : '收起在线成员';
    });
</script>
</body>
</html>
