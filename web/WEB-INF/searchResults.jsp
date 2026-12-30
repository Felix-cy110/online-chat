<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ page import="cn.onlinechat.model.Customer,cn.onlinechat.model.SearchHit,cn.onlinechat.utils.UrlUtils,java.time.ZoneId,java.time.format.DateTimeFormatter,java.util.Locale" %>
<%@ include file="/WEB-INF/html.jspf" %>
<%@ include file="/WEB-INF/avatar.jspf" %>
<%!
    private String highlightSnippet(String raw, String query) {
        if (raw == null) return "";
        String text = raw.replace('\r', ' ').replace('\n', ' ').trim();
        if (text.isEmpty() || query == null || query.isEmpty()) return escape(text);
        String lowerText = text.toLowerCase(Locale.ROOT);
        String lowerQuery = query.toLowerCase(Locale.ROOT);
        int first = lowerText.indexOf(lowerQuery);
        int start = 0;
        int end = text.length();
        if (text.length() > 140) {
            if (first >= 0) {
                start = Math.max(0, first - 45);
                end = Math.min(text.length(), start + 140);
                if (end == text.length()) {
                    start = Math.max(0, end - 140);
                }
            } else {
                end = 140;
            }
        }
        String slice = text.substring(start, end);
        String lowerSlice = slice.toLowerCase(Locale.ROOT);
        StringBuilder out = new StringBuilder();
        if (start > 0) out.append('…');
        int pos = 0;
        int qLen = lowerQuery.length();
        while (pos < slice.length()) {
            int hit = lowerSlice.indexOf(lowerQuery, pos);
            if (hit < 0) {
                out.append(escape(slice.substring(pos)));
                break;
            }
            out.append(escape(slice.substring(pos, hit)));
            out.append("<mark>").append(escape(slice.substring(hit, hit + qLen))).append("</mark>");
            pos = hit + qLen;
        }
        if (end < text.length()) out.append('…');
        return out.toString();
    }

    private String channelLabel(String type) {
        if ("public".equals(type)) return "公共";
        if ("dm".equals(type)) return "私聊";
        return "房间";
    }
%>
<%
    String query = (String) request.getAttribute("searchQuery");
    if (query == null) query = "";
    SearchHit.SearchPage pageData = (SearchHit.SearchPage) request.getAttribute("searchPage");
    DateTimeFormatter timeFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());
    int count = pageData == null ? 0 : pageData.getHits().size();
    boolean hasMore = pageData != null && pageData.hasMore();
    int lastId = count > 0 ? pageData.getHits().get(count - 1).getMsgId() : 0;
    String ctx = request.getContextPath();
%>
<div class="search-meta" hidden
     data-has-more="<%= hasMore %>"
     data-last-id="<%= lastId %>"
     data-count="<%= count %>"></div>
<% if (pageData == null || pageData.getHits().isEmpty()) { %>
<p class="search-empty"><%= query.isEmpty() ? "输入关键词，搜索公共聊天室、已加入房间及私聊的全部历史消息。" : "未找到包含「" + escape(query) + "」的消息。" %></p>
<% } else {
    for (SearchHit hit : pageData.getHits()) {
        String href = UrlUtils.messageUrl(ctx, hit.getRoomNo(), hit.getMsgId());
        String bodyText = hit.getBody();
        if (!hit.getAttachmentName().isEmpty()) {
            String prefix = hit.getAttachmentName();
            int newline = bodyText.indexOf('\n');
            if (bodyText.startsWith("[") && newline >= 0 && bodyText.substring(0, newline).contains(prefix)) {
                bodyText = bodyText.substring(newline + 1).trim();
            }
        }
%>
<a class="search-result-item" href="<%= href %>" data-room="<%= escape(hit.getRoomNo()) %>" data-msg-id="<%= hit.getMsgId() %>">
    <span class="search-item-avatar"><%= avatar(hit.getSender()) %></span>
    <span class="search-item-body">
        <span class="search-item-top">
            <span class="search-sender"><%= escape(hit.getSender().getName()) %></span>
            <span class="search-channel-tag type-<%= escape(hit.getChannelType()) %>"><%= channelLabel(hit.getChannelType()) %> · <%= escape(hit.getChannelName()) %></span>
            <time><%= timeFmt.format(hit.getSentAt()) %></time>
        </span>
        <% if (!bodyText.isEmpty()) { %>
        <span class="search-snippet"><%= highlightSnippet(bodyText, query) %></span>
        <% } %>
        <% if (!hit.getAttachmentName().isEmpty()) { %>
        <span class="search-attachment-tag">附件：<%= highlightSnippet(hit.getAttachmentName(), query) %></span>
        <% } %>
    </span>
</a>
<%  }
} %>
