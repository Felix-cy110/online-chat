package cn.onlinechat.web;

import cn.onlinechat.config.ChatConfig;
import cn.onlinechat.enums.SearchScope;
import cn.onlinechat.model.Customer;
import cn.onlinechat.model.SearchHit;
import cn.onlinechat.utils.TextUtils;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.SQLException;

@WebServlet("/searchMessages")
public class SearchServlet extends BaseServlet {
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        response.setHeader("Cache-Control", "no-store, no-cache, must-revalidate");
        Customer viewer = (Customer) request.getSession(false).getAttribute("customer");
        String query = TextUtils.trimToEmpty(request.getParameter("q"));
        query = TextUtils.truncate(query, ChatConfig.MAX_QUERY_LENGTH);
        SearchScope scope = SearchScope.fromParameter(request.getParameter("scope"));
        Integer beforeId = null;
        String beforeParam = request.getParameter("before");
        if (beforeParam != null && !beforeParam.trim().isEmpty()) {
            try {
                beforeId = Integer.valueOf(beforeParam.trim());
                if (beforeId <= 0) throw new NumberFormatException();
            } catch (NumberFormatException invalid) {
                response.sendError(HttpServletResponse.SC_BAD_REQUEST);
                return;
            }
        }
        try {
            SearchHit.SearchPage page = services.search().searchMessages(viewer.getAccount(), query, scope, beforeId);
            request.setAttribute("searchQuery", query);
            request.setAttribute("searchScope", scope.getValue());
            request.setAttribute("searchPage", page);
            request.getRequestDispatcher("/WEB-INF/searchResults.jsp").forward(request, response);
        } catch (SQLException failure) {
            throw new ServletException("搜索聊天记录失败", failure);
        }
    }
}
