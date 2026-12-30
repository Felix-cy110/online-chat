package cn.onlinechat.web;

import cn.onlinechat.config.ApplicationConfig;
import cn.onlinechat.model.Room;
import cn.onlinechat.service.RoomService;

import javax.servlet.http.HttpServletRequest;

import java.sql.SQLException;
import java.util.List;
import java.util.Set;

final class RoomSidebar {
    private RoomSidebar() { }

    static void prepare(HttpServletRequest request, ApplicationConfig services, String account,
                        String currentRoom, Set<String> onlineAccounts) throws SQLException {
        RoomService rooms = services.rooms();
        request.setAttribute("currentRoom", currentRoom);
        request.setAttribute("myDms", services.dms().listUserDms(account, currentRoom));
        request.setAttribute("onlineAccounts", onlineAccounts);
        List<Room> myRooms = rooms.listUserRooms(account);
        request.setAttribute("myRooms", myRooms);
        request.setAttribute("roomUnreadCounts", rooms.unreadCountsForRooms(account, myRooms, currentRoom));
        request.setAttribute("pendingCounts", rooms.pendingRequestCountsForOwner(account));
        request.setAttribute("myApplications", rooms.listUserApplications(account));
    }
}
