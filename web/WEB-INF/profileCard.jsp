<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ page import="cn.onlinechat.model.Profile,cn.onlinechat.model.Customer" %>
<%@ include file="/WEB-INF/html.jspf" %>
<%@ include file="/WEB-INF/avatar.jspf" %>
<%
    Customer viewer = (Customer) session.getAttribute("customer");
    Profile profile = (Profile) request.getAttribute("profile");
    Customer member = new Customer(profile.getAccount(), profile.getName());
%>
<section class="profile-card-content">
    <div class="profile-card-cover"></div>
    <div class="profile-card-main">
        <%= avatar(member) %>
        <h2><%= escape(profile.getName()) %></h2>
        <p class="profile-card-bio"><%= profile.getBio().isEmpty() ? "暂无个人简介" : escape(profile.getBio()) %></p>
        <% if (viewer != null && !viewer.getAccount().equals(profile.getAccount())) { %>
        <div class="profile-card-actions">
            <button type="button" class="profile-dm-btn" data-dm-account="<%= escape(profile.getAccount()) %>">发起私聊</button>
        </div>
        <% } %>
        <dl>
            <div><dt>账号</dt><dd><%= escape(profile.getAccount()) %></dd></div>
            <% if (!profile.getDepartment().isEmpty()) { %><div><dt>部门</dt><dd><%= escape(profile.getDepartment()) %></dd></div><% } %>
            <% if (!profile.getPhone().isEmpty()) { %><div><dt>手机号</dt><dd><%= escape(profile.getPhone()) %></dd></div><% } %>
            <% if (!profile.getEmail().isEmpty()) { %><div><dt>邮箱</dt><dd><%= escape(profile.getEmail()) %></dd></div><% } %>
        </dl>
    </div>
</section>

