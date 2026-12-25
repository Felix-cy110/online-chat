<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ page import="cn.onlinechat.model.Customer,cn.onlinechat.model.Profile,cn.onlinechat.model.Room,java.net.URLEncoder" %>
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
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>个人资料 · 在线交流系统</title>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/assets/style.css?v=search1">
</head>
<body class="profile-page">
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
</body>
</html>

