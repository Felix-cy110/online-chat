package cn.onlinechat.web;

import cn.onlinechat.config.ChatConfig;
import cn.onlinechat.config.UploadConfig;
import cn.onlinechat.exception.RoomAccessException;
import cn.onlinechat.model.Attachment;
import cn.onlinechat.model.ChatMessage;
import cn.onlinechat.model.Customer;
import cn.onlinechat.model.Room;
import cn.onlinechat.service.AttachmentService.Upload;
import cn.onlinechat.utils.TextUtils;
import cn.onlinechat.utils.UrlUtils;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;

@WebServlet(value = "/attachment", loadOnStartup = 1)
public class AttachmentServlet extends BaseServlet {
    // 一个会话只保留一个进行中的任务。新任务会取消旧任务，会话销毁时也通过此键回收临时文件。
    static final String PENDING = "pendingUpload";

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
        request.setCharacterEncoding("UTF-8");
        response.setHeader("Cache-Control", "no-store");
        if (!"1".equals(request.getHeader("X-Chat-Upload"))) {
            response.sendError(403);
            return;
        }
        HttpSession session = request.getSession(false);
        Customer viewer = (Customer) session.getAttribute("customer");
        String action = request.getParameter("action");
        try {
            if ("start".equals(action)) {
                String roomNo = Room.normalizeRoomNo(request.getParameter("room"));
                services.rooms().requireAccess(roomNo, viewer.getAccount());
                long size = Long.parseLong(request.getParameter("size"));
                if (size > UploadConfig.MAX_ATTACHMENT_BYTES) {
                    response.sendError(413);
                    return;
                }
                if (size < 0) throw new IllegalArgumentException();
                synchronized (session) {
                    Upload old = (Upload) session.getAttribute(PENDING);
                    if (old != null) old.cancel();
                    Upload next = services.attachments().start(roomNo, request.getParameter("name"), (int) size);
                    session.setAttribute(PENDING, next);
                    response.setContentType("text/plain;charset=UTF-8");
                    response.getWriter().write(next.getId());
                }
                return;
            }

            Upload upload = (Upload) session.getAttribute(PENDING);
            if (upload == null || !upload.getId().equals(request.getParameter("id"))) {
                response.sendError(409);
                return;
            }
            if ("chunk".equals(action)) {
                services.rooms().requireAccess(upload.getRoomNo(), viewer.getAccount());
                upload.append(Integer.parseInt(request.getParameter("offset")),
                        request.getContentLengthLong(), request.getInputStream());
            } else if ("cancel".equals(action) || "finish".equals(action)) {
                if ("finish".equals(action)) {
                    services.rooms().requireAccess(upload.getRoomNo(), viewer.getAccount());
                    String target = request.getParameter("replyTo");
                    ChatMessage.Quote quote = target == null || target.isEmpty()
                            ? null : services.messages().quote(upload.getRoomNo(), viewer.getAccount(), Integer.parseInt(target));
                    String caption = request.getParameter("msg");
                    if (caption != null && caption.length() > ChatConfig.MAX_MESSAGE_LENGTH) throw new IllegalArgumentException();
                    services.messages().postAttachment(session.getId(), upload, TextUtils.trimToEmpty(caption), quote);
                } else {
                    upload.cancel();
                }
                synchronized (session) {
                    // 完成或取消请求可能晚于下一次上传的开始，避免误删已经替换的新任务。
                    if (session.getAttribute(PENDING) == upload) session.removeAttribute(PENDING);
                }
            } else {
                throw new IllegalArgumentException();
            }
            response.setStatus(HttpServletResponse.SC_NO_CONTENT);
        } catch (RoomAccessException denied) {
            synchronized (session) {
                Upload pending = (Upload) session.getAttribute(PENDING);
                if (pending != null) {
                    try { pending.cancel(); } catch (IOException ignored) { }
                    session.removeAttribute(PENDING);
                }
            }
            session.setAttribute("roomNotice", denied.getMessage());
            response.setHeader("X-Room-Redirect", request.getContextPath() + "/chatForm.jsp");
            response.sendError(denied.getAccess().getHttpStatus());
        } catch (IllegalArgumentException invalid) {
            response.sendError(400);
        } catch (SQLException | IOException failure) {
            getServletContext().log("附件保存失败", failure);
            response.sendError(500);
        }
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException, ServletException {
        Customer viewer = (Customer) request.getSession(false).getAttribute("customer");
        Attachment file;
        try {
            file = services.messages().attachment(Integer.parseInt(request.getParameter("id")), viewer.getAccount());
        } catch (RoomAccessException denied) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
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
        Path path = services.attachments().path(file, thumb);
        if (!Files.isRegularFile(path)) {
            response.sendError(404);
            return;
        }
        response.setHeader("Cache-Control", "private, no-store");
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("Content-Security-Policy", "default-src 'none'; sandbox");
        response.setContentType(thumb ? "image/png" : inline ? file.getType() : "application/octet-stream");
        String encoded = UrlUtils.encode(file.getName()).replace("+", "%20");
        response.setHeader("Content-Disposition", (inline ? "inline" : "attachment") + "; filename*=UTF-8''" + encoded);
        response.setContentLengthLong(Files.size(path));
        Files.copy(path, response.getOutputStream());
    }
}
