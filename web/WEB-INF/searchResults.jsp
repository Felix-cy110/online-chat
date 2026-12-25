<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ page import="cn.onlinechat.model.Customer,cn.onlinechat.model.SearchHit,java.net.URLEncoder,java.time.ZoneId,java.time.format.DateTimeFormatter,java.util.Locale" %>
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
    int count = pageData == null ? 0 : pageData.hits.size();
    boolean hasMore = pageData != null && pageData.hasMore;
    int lastId = count > 0 ? pageData.hits.get(count - 1).msgId : 0;
    String ctx = request.getContextPath();
%>
<div class="search-meta" hidden
     data-has-more="<%= hasMore %>"
     data-last-id="<%= lastId %>"
     data-count="<%= count %>"></div>
<% if (pageData == null || pageData.hits.isEmpty()) { %>
<p class="search-empty"><%= query.isEmpty() ? "输入关键词，搜索公共聊天室、已加入房间及私聊的全部历史消息。" : "未找到包含「" + escape(query) + "」的消息。" %></p>
<% } else {
    for (SearchHit hit : pageData.hits) {
        String href = ctx + "/chatForm.jsp?room=" + URLEncoder.encode(hit.roomNo, "UTF-8") + "&jump=" + hit.msgId;
        String bodyText = hit.body;
        if (!hit.attachmentName.isEmpty()) {
            String prefix = hit.attachmentName;
            int newline = bodyText.indexOf('\n');
            if (bodyText.startsWith("[") && newline >= 0 && bodyText.substring(0, newline).contains(prefix)) {
                bodyText = bodyText.substring(newline + 1).trim();
            }
        }
%>
<a class="search-result-item" href="<%= href %>" data-room="<%= escape(hit.roomNo) %>" data-msg-id="<%= hit.msgId %>">
    <span class="search-item-avatar"><%= avatar(hit.sender) %></span>
    <span class="search-item-body">
        <span class="search-item-top">
            <span class="search-sender"><%= escape(hit.sender.getName()) %></span>
            <span class="search-channel-tag type-<%= escape(hit.channelType) %>"><%= channelLabel(hit.channelType) %> · <%= escape(hit.channelName) %></span>
            <time><%= timeFmt.format(hit.sentAt) %></time>
        </span>
        <% if (!bodyText.isEmpty()) { %>
        <span class="search-snippet"><%= highlightSnippet(bodyText, query) %></span>
        <% } %>
        <% if (!hit.attachmentName.isEmpty()) { %>
        <span class="search-attachment-tag">附件：<%= highlightSnippet(hit.attachmentName, query) %></span>
        <% } %>
    </span>
</a>
<%  }
} %>
