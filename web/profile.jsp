<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ page import="cn.onlinechat.model.Customer,cn.onlinechat.model.Profile,cn.onlinechat.model.Room,cn.onlinechat.service.AvatarStore,java.net.URLEncoder,java.util.UUID" %>
<%@ include file="/WEB-INF/html.jspf" %>
<%@ include file="/WEB-INF/avatar.jspf" %>
<%
    Customer customer = (Customer) session.getAttribute("customer");
    Profile profile = (Profile) request.getAttribute("profile");
    if (profile == null) { response.sendRedirect(request.getContextPath() + "/profileForm"); return; }
    String backRoom = (String) request.getAttribute("backRoom");
    if (backRoom == null || backRoom.isEmpty()) backRoom = Room.PUBLIC_NO;
    String backUrl = request.getContextPath() + "/chatForm.jsp"
            + (Room.PUBLIC_NO.equals(backRoom) ? "" : "?room=" + URLEncoder.encode(backRoom, "UTF-8"));
    String profileToken = (String) session.getAttribute("profileToken");
    if (profileToken == null) {
        profileToken = UUID.randomUUID().toString();
        session.setAttribute("profileToken", profileToken);
    }
    AvatarStore avatarStore = AvatarStore.current();
    boolean hasCustomAvatar = avatarStore != null && avatarStore.hasCustomAvatar(customer.getAccount());
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>个人资料 · 在线交流系统</title>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/assets/style.css?v=avatar1">
    <script defer src="${pageContext.request.contextPath}/assets/avatar-cropper.js?v=avatar1"></script>
</head>
<body class="profile-page" data-profile-token="<%= escape(profileToken) %>">
<%@ include file="/WEB-INF/notice.jspf" %>
<main class="profile-shell">
    <header class="profile-header">
        <a class="back-chat" href="<%= backUrl %>">‹ 返回聊天室</a>
        <h1>个人资料</h1>
        <span class="profile-header-user"><%= avatar(customer) %><%= escape(customer.getName()) %></span>
    </header>
    <div class="profile-layout">
        <aside class="profile-sidebar">
            <jsp:include page="/WEB-INF/profileCard.jsp" />
            <div class="avatar-toolbar">
                <input id="avatar-file-input" type="file" accept="image/png,image/jpeg,image/gif,image/webp" hidden>
                <div class="avatar-toolbar-actions">
                    <button type="button" id="open-avatar-upload">更换头像</button>
                    <button type="button" id="reset-avatar" class="secondary"<%= hasCustomAvatar ? "" : " hidden" %>>恢复默认</button>
                </div>
                <p id="avatar-status" class="avatar-status" aria-live="polite">支持 PNG / JPG / GIF / WebP，可拖拽缩放裁剪</p>
                <template id="default-avatar-template"><%= defaultAvatar(customer) %></template>
            </div>
        </aside>
        <section class="profile-panel">
            <div class="profile-heading"><h2>基本信息</h2><p>除姓名外均为选填，填写后所有登录成员可见。</p></div>
            <form class="profile-form" action="${pageContext.request.contextPath}/profileAction" method="post">
                <input type="hidden" name="token" value="${sessionScope.profileToken}">
                <label for="profile-name">姓名</label>
                <input id="profile-name" name="name" maxlength="40" value="<%= escape(profile.name) %>" required>
                <label for="profile-bio">个人简介</label>
                <textarea id="profile-bio" name="bio" maxlength="500" rows="4" placeholder="介绍一下自己"><%= escape(profile.bio) %></textarea>
                <label for="profile-department">部门</label>
                <input id="profile-department" name="department" maxlength="60" placeholder="选填" value="<%= escape(profile.department) %>">
                <label for="profile-phone">手机号</label>
                <input id="profile-phone" name="phone" type="tel" maxlength="40" autocomplete="tel" placeholder="选填" value="<%= escape(profile.phone) %>">
                <label for="profile-email">邮箱</label>
                <input id="profile-email" name="email" type="email" maxlength="100" autocomplete="email" placeholder="选填" value="<%= escape(profile.email) %>">

                <div class="profile-section-title"><h2>修改密码</h2><p>不修改时留空即可。</p></div>
                <label for="profile-current">当前密码</label>
                <input id="profile-current" name="currentPassword" type="password" maxlength="40" autocomplete="current-password" placeholder="仅在修改密码时填写">
                <label for="profile-new">新密码</label>
                <input id="profile-new" name="newPassword" type="password" minlength="6" maxlength="40" autocomplete="new-password" placeholder="6 到 40 个字符">
                <label for="profile-confirm">确认新密码</label>
                <input id="profile-confirm" name="confirmPassword" type="password" minlength="6" maxlength="40" autocomplete="new-password" placeholder="再次输入新密码">
                <div class="profile-actions">
                    <a class="secondary" href="<%= backUrl %>">取消</a>
                    <button type="submit">保存资料</button>
                </div>
            </form>
        </section>
    </div>
</main>
<dialog id="avatar-crop-dialog" class="room-dialog avatar-crop-dialog" aria-labelledby="avatar-crop-title">
    <div class="search-dialog-header">
        <h2 id="avatar-crop-title">裁剪头像</h2>
        <button type="button" class="dialog-close" id="avatar-crop-cancel-top" aria-label="取消裁剪">×</button>
    </div>
    <div class="crop-workspace">
        <canvas id="avatar-crop-canvas" width="560" height="560" aria-label="拖拽调整头像位置"></canvas>
        <div class="crop-previews" aria-label="头像预览">
            <p class="crop-preview-label">实时预览</p>
            <canvas id="avatar-preview-lg" width="128" height="128"></canvas>
            <small>64 × 64</small>
            <canvas id="avatar-preview-sm" width="72" height="72"></canvas>
            <small>36 × 36</small>
        </div>
    </div>
    <div class="crop-controls">
        <div class="crop-zoom-row">
            <button type="button" class="secondary crop-mini-btn" id="avatar-zoom-out" aria-label="缩小">−</button>
            <input id="avatar-zoom" type="range" min="1" max="4" step="0.01" value="1" aria-label="缩放比例">
            <button type="button" class="secondary crop-mini-btn" id="avatar-zoom-in" aria-label="放大">+</button>
        </div>
        <div class="crop-extra-btns">
            <button type="button" class="secondary" id="avatar-rotate">旋转 90°</button>
            <button type="button" class="secondary" id="avatar-reset-transform">重置</button>
        </div>
    </div>
    <p class="crop-hint">拖拽图片移动位置，滚轮或滑块缩放，保存后自动同步至聊天室。</p>
    <div class="dialog-actions">
        <button type="button" class="secondary" id="avatar-crop-cancel">取消</button>
        <button type="button" id="avatar-crop-save">保存头像</button>
    </div>
</dialog>
</body>
</html>

