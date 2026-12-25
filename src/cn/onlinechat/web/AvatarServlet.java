package cn.onlinechat.web;

import cn.onlinechat.model.Customer;
import cn.onlinechat.service.AvatarStore;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;

@WebServlet("/avatar")
public class AvatarServlet extends HttpServlet {
    private AvatarStore store;

    @Override
    public void init() {
        store = (AvatarStore) getServletContext().getAttribute(AppContextListener.AVATAR_STORE);
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        Path file = store.resolveFile(request.getParameter("k"));
        if (file == null || !Files.isRegularFile(file)) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        response.setHeader("Cache-Control", "private, max-age=86400");
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("Content-Security-Policy", "default-src 'none'; sandbox");
        response.setContentType("image/png");
        response.setContentLengthLong(Files.size(file));
        Files.copy(file, response.getOutputStream());
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
        response.setHeader("Cache-Control", "no-store");
        HttpSession session = request.getSession(false);
        String expectedToken = session == null ? null : (String) session.getAttribute("profileToken");
        String providedToken = request.getHeader("X-Profile-Token");
        if (providedToken == null || providedToken.isEmpty()) {
            providedToken = request.getParameter("token");
        }
        if (!"1".equals(request.getHeader("X-Chat-Upload"))
                || expectedToken == null || !expectedToken.equals(providedToken)) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        Customer viewer = (Customer) session.getAttribute("customer");
        String action = request.getParameter("action");
        try {
            if ("reset".equals(action)) {
                store.clear(viewer.getAccount());
                response.setStatus(HttpServletResponse.SC_NO_CONTENT);
                return;
            }
            if ("upload".equals(action)) {
                long declared = request.getContentLengthLong();
                if (declared > AvatarStore.MAX_UPLOAD_BYTES) {
                    sendTextError(response, HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE, "头像图片不能超过 5 MB。");
                    return;
                }
                byte[] bytes = readLimited(request.getInputStream(), AvatarStore.MAX_UPLOAD_BYTES);
                if (bytes == null) {
                    sendTextError(response, HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE, "头像图片不能超过 5 MB。");
                    return;
                }
                String url = store.save(viewer.getAccount(), bytes);
                response.setStatus(HttpServletResponse.SC_OK);
                response.setContentType("text/plain;charset=UTF-8");
                response.getWriter().write(url);
                return;
            }
            sendTextError(response, HttpServletResponse.SC_BAD_REQUEST, "不支持的操作。");
        } catch (IllegalArgumentException invalid) {
            sendTextError(response, HttpServletResponse.SC_BAD_REQUEST, invalid.getMessage());
        } catch (SQLException | IOException failure) {
            getServletContext().log("头像保存失败", failure);
            sendTextError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "头像保存失败，请稍后重试。");
        }
    }

    private byte[] readLimited(InputStream in, int maxBytes) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[16384];
        int total = 0;
        int read;
        while ((read = in.read(buffer)) >= 0) {
            total += read;
            if (total > maxBytes) return null;
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    private void sendTextError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("text/plain;charset=UTF-8");
        response.getWriter().write(message == null ? "" : message);
    }
}
