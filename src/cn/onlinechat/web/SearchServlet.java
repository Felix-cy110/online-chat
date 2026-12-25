package cn.onlinechat.web;

import cn.onlinechat.model.Customer;
import cn.onlinechat.model.SearchHit;
import cn.onlinechat.service.ChatRoom;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;
import java.util.Collections;

@WebServlet("/searchMessages")
public class SearchServlet extends HttpServlet {
    private ChatRoom chatRoom;

    @Override
    public void init() {
        chatRoom = (ChatRoom) getServletContext().getAttribute(AppContextListener.CHAT_ROOM);
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        response.setHeader("Cache-Control", "no-store, no-cache, must-revalidate");
        Customer viewer = (Customer) request.getSession(false).getAttribute("customer");
        String query = request.getParameter("q");
        if (query == null) query = "";
        query = query.trim();
        if (query.length() > 100) query = query.substring(0, 100);
        String scope = request.getParameter("scope");
        if (scope == null || (!"public".equals(scope) && !"room".equals(scope) && !"dm".equals(scope))) {
            scope = "all";
        }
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
            SearchHit.SearchPage page = query.isEmpty()
                    ? new SearchHit.SearchPage(Collections.emptyList(), false)
                    : chatRoom.searchMessages(viewer.getAccount(), query, scope, beforeId);
            request.setAttribute("searchQuery", query);
            request.setAttribute("searchScope", scope);
            request.setAttribute("searchPage", page);
            request.getRequestDispatcher("/WEB-INF/searchResults.jsp").forward(request, response);
        } catch (SQLException failure) {
            throw new ServletException("搜索聊天记录失败", failure);
        }
    }
}
