<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ page import="cn.onlinechat.model.Profile,cn.onlinechat.model.Customer" %>
<%@ include file="/WEB-INF/html.jspf" %>
<%@ include file="/WEB-INF/avatar.jspf" %>
<%
    Profile profile = (Profile) request.getAttribute("profile");
    Customer member = new Customer(profile.account, profile.name);
%>
<section class="profile-card-content">
    <div class="profile-card-cover"></div>
    <div class="profile-card-main">
        <%= avatar(member) %>
        <h2><%= escape(profile.name) %></h2>
        <p class="profile-card-bio"><%= profile.bio.isEmpty() ? "暂无个人简介" : escape(profile.bio) %></p>
        <dl>
            <div><dt>账号</dt><dd><%= escape(profile.account) %></dd></div>
            <% if (!profile.department.isEmpty()) { %><div><dt>部门</dt><dd><%= escape(profile.department) %></dd></div><% } %>
            <% if (!profile.phone.isEmpty()) { %><div><dt>手机号</dt><dd><%= escape(profile.phone) %></dd></div><% } %>
            <% if (!profile.email.isEmpty()) { %><div><dt>邮箱</dt><dd><%= escape(profile.email) %></dd></div><% } %>
        </dl>
    </div>
</section>

