package cn.onlinechat.web;

import cn.onlinechat.model.Attachment;
import cn.onlinechat.model.ChatMessage;
import cn.onlinechat.service.AttachmentStore;
import cn.onlinechat.service.AttachmentStore.Upload;
import cn.onlinechat.service.ChatRoom;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.File;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;

@WebServlet(value = "/attachment", loadOnStartup = 1)
public class AttachmentServlet extends HttpServlet {
    static final String PENDING = "pendingUpload";
    private AttachmentStore store;
    private ChatRoom room;

    @Override
    public void init() throws ServletException {
        room = (ChatRoom) getServletContext().getAttribute(AppContextListener.CHAT_ROOM);
        File database = new File((String) getServletContext().getAttribute(AppContextListener.DATABASE_PATH));
        try {
            store = new AttachmentStore(database.toPath().getParent().resolve("uploads"));
        } catch (IOException failure) {
            throw new ServletException("无法创建附件目录", failure);
        }
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
        request.setCharacterEncoding("UTF-8");
        response.setHeader("Cache-Control", "no-store");
        if (!"1".equals(request.getHeader("X-Chat-Upload"))) {
            response.sendError(403);
            return;
        }
        HttpSession session = request.getSession(false);
        String action = request.getParameter("action");
        try {
            if ("start".equals(action)) {
                long size = Long.parseLong(request.getParameter("size"));
                if (size > AttachmentStore.MAX_BYTES) {
                    response.sendError(413);
                    return;
                }
                if (size < 0) throw new IllegalArgumentException();
                synchronized (session) {
                    Upload old = (Upload) session.getAttribute(PENDING);
                    if (old != null) old.cancel();
                    Upload next = store.new Upload(request.getParameter("name"), (int) size);
                    session.setAttribute(PENDING, next);
                    response.setContentType("text/plain;charset=UTF-8");
                    response.getWriter().write(next.id);
                }
                return;
            }

            Upload upload = (Upload) session.getAttribute(PENDING);
            if (upload == null || !upload.id.equals(request.getParameter("id"))) {
                response.sendError(409);
                return;
            }
            if ("chunk".equals(action)) {
                upload.append(Integer.parseInt(request.getParameter("offset")),
                        request.getContentLengthLong(), request.getInputStream());
            } else if ("cancel".equals(action) || "finish".equals(action)) {
                if ("finish".equals(action)) {
                    String target = request.getParameter("replyTo");
                    ChatMessage.Quote quote = target == null || target.isEmpty() ? null : room.quote(Integer.parseInt(target));
                    String caption = request.getParameter("msg");
                    if (caption != null && caption.length() > 500) throw new IllegalArgumentException();
                    upload.publish(room, session.getId(), caption == null ? "" : caption.trim(), quote);
                } else {
                    upload.cancel();
                }
                synchronized (session) {
                    if (session.getAttribute(PENDING) == upload) session.removeAttribute(PENDING);
                }
            } else {
                throw new IllegalArgumentException();
            }
            response.setStatus(HttpServletResponse.SC_NO_CONTENT);
        } catch (IllegalArgumentException invalid) {
            response.sendError(400);
        } catch (SQLException | IOException failure) {
            getServletContext().log("附件保存失败", failure);
            response.sendError(500);
        }
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException, ServletException {
        Attachment file;
        try {
            file = room.attachment(Integer.parseInt(request.getParameter("id")));
        } catch (NumberFormatException invalid) {
            response.sendError(400);
            return;
        } catch (SQLException failure) {
            throw new ServletException(failure);
        }
        String view = request.getParameter("view");
        boolean thumb = "thumb".equals(view);
        boolean inline = thumb || "image".equals(view);
        if (file == null || (inline && !file.isImage())) {
            response.sendError(404);
            return;
        }
        Path path = store.path(file, thumb);
        if (!Files.isRegularFile(path)) {
            response.sendError(404);
            return;
        }
        response.setHeader("Cache-Control", "private, no-store");
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("Content-Security-Policy", "default-src 'none'; sandbox");
        response.setContentType(thumb ? "image/png" : inline ? file.type : "application/octet-stream");
        String encoded = URLEncoder.encode(file.name, "UTF-8").replace("+", "%20");
        response.setHeader("Content-Disposition", (inline ? "inline" : "attachment") + "; filename*=UTF-8''" + encoded);
        response.setContentLengthLong(Files.size(path));
        Files.copy(path, response.getOutputStream());
    }
}
