<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ page import="cn.onlinechat.model.Customer,cn.onlinechat.model.ChatMessage" %>
<%@ include file="/WEB-INF/html.jspf" %>
<%@ include file="/WEB-INF/avatar.jspf" %>
<%
    Customer customer = (Customer) session.getAttribute("customer");
    ChatMessage.Quote quote = (ChatMessage.Quote) request.getAttribute("quote");
    if (customer == null) { response.sendRedirect(request.getContextPath() + "/loginForm.jsp"); return; }
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>聊天室 · 在线交流系统</title>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/assets/style.css?v=profile1">
    <script defer src="${pageContext.request.contextPath}/assets/profile.js?v=profile1"></script>
    <script defer src="${pageContext.request.contextPath}/assets/mentions.js?v=files1"></script>
    <script defer src="${pageContext.request.contextPath}/assets/attachments.js?v=files1"></script>
</head>
<body class="chat-page">
<%@ include file="/WEB-INF/notice.jspf" %>
<main class="chat-shell">
    <header class="chat-header">
        <svg class="room-icon" viewBox="0 0 36 36" fill="none" aria-hidden="true">
            <rect width="36" height="36" rx="10" fill="#3370ff"/>
            <path d="M8 13a5 5 0 0 1 5-5h10a5 5 0 0 1 5 5v7a5 5 0 0 1-5 5h-6l-6 4v-4.4A5 5 0 0 1 8 20Z" fill="white"/>
            <path d="M13 14h10m-10 5h6" stroke="#3370ff" stroke-width="2" stroke-linecap="round"/>
        </svg>
        <h1>公共聊天室</h1>
        <button type="button" id="toggle-members" aria-controls="members-panel" aria-expanded="true" title="收起在线成员" aria-label="在线成员">
            <svg viewBox="0 0 24 24" aria-hidden="true"><rect x="3" y="4" width="18" height="16" rx="3"/><path d="M15 4v16"/></svg>
        </button>
        <a class="viewer" href="${pageContext.request.contextPath}/profileForm" title="编辑个人资料"><%= avatar(customer) %><span><%= escape(customer.getName()) %></span></a>
        <a href="${pageContext.request.contextPath}/logoutAction">
            <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M10 4H5a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h5m6-13 5 5-5 5M9 12h12"/></svg>退出登录
        </a>
    </header>
    <div class="chat-layout">
        <div class="conversation-viewport">
            <iframe class="conversation-panel" src="${pageContext.request.contextPath}/msgs.jsp?view=messages" title="聊天消息"></iframe>
        </div>
        <aside class="online-panel" id="members-panel" aria-label="在线成员">
            <iframe src="${pageContext.request.contextPath}/msgs.jsp?view=users" title="当前在线用户"></iframe>
        </aside>
        <form class="composer" action="${pageContext.request.contextPath}/chatAction" method="post">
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
