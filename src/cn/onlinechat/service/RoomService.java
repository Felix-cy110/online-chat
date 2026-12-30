package cn.onlinechat.service;

import cn.onlinechat.model.AccessResult;
import cn.onlinechat.model.ApplyResult;
import cn.onlinechat.model.Customer;
import cn.onlinechat.model.Room;
import cn.onlinechat.model.RoomRequest;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;

public interface RoomService {
    AccessResult checkAccess(String rawRoomNo, String account) throws SQLException;

    Room requireAccess(String rawRoomNo, String account) throws SQLException;

    Map<String, Integer> unreadCountsForRooms(String account, List<Room> userRooms,
            String rawActiveRoomNo) throws SQLException;

    List<Customer> getRoomMembers(String rawRoomNo) throws SQLException;

    List<Customer> getOnlineRoomMembers(String rawRoomNo) throws SQLException;

    List<Customer> getOfflineRoomMembers(String rawRoomNo) throws SQLException;

    Room createRoom(String sessionId, String requestedNo, String name,
            String description) throws SQLException;

    Room updateRoom(String sessionId, String rawRoomNo, String name, String description,
            String announcement) throws SQLException;

    ApplyResult applyToJoin(String sessionId, String roomNo) throws SQLException;

    boolean cancelOrDismissRequest(String sessionId, String roomNo) throws SQLException;

    Customer approveRequest(String sessionId, String rawRoomNo, String targetAccount) throws SQLException;

    boolean rejectRequest(String sessionId, String rawRoomNo, String targetAccount) throws SQLException;

    Customer kickMember(String sessionId, String rawRoomNo, String targetAccount) throws SQLException;

    boolean leaveRoom(String sessionId, String rawRoomNo) throws SQLException;

    Room dissolveRoom(String sessionId, String rawRoomNo) throws SQLException;

    List<Room> listUserRooms(String account) throws SQLException;

    Map<String, Integer> pendingRequestCountsForOwner(String account) throws SQLException;

    List<RoomRequest> listPendingRequestsForRoom(String rawRoomNo, String viewerAccount) throws SQLException;

    List<RoomRequest> listUserApplications(String account) throws SQLException;
}
