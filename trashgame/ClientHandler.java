
package trashgame;

import java.io.*;
import java.net.*;
import java.util.List;
import java.util.Map;

public class ClientHandler extends Thread {
    private Socket socket;
    private BufferedReader in;
    private PrintWriter out;
    
    private String username;
    private int userId = -1;
    private Integer currentRoomId = null;
    private Integer currentSessionId = null;
    
    private volatile boolean running = true;

    public ClientHandler(Socket socket) {
        this.socket = socket;
    }
    
    public String getUsername() {
        return username;
    }
    
    public int getUserId() {
        return userId;
    }
    
    public Integer getCurrentRoomId() {
        return currentRoomId;
    }
    
    public void setCurrentRoomId(Integer roomId) {
        this.currentRoomId = roomId;
    }
    
    public Integer getCurrentSessionId() {
        return currentSessionId;
    }
    
    public void setCurrentSessionId(Integer sessionId) {
        this.currentSessionId = sessionId;
    }

    @Override
    public void run() {
        try {
            in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            out = new PrintWriter(socket.getOutputStream(), true);

            String line;
            while (running && (line = in.readLine()) != null) {
                System.out.println("📨 Received: " + line);
                handleMessage(line);
            }
        } catch (IOException e) {
            System.err.println("❌ ClientHandler error: " + e.getMessage());
        } finally {
            cleanup();
        }
    }

    private void handleMessage(String msg) {
        String[] parts = msg.split(":", -1);  // -1 to keep empty strings
        if (parts.length == 0) return;
        
        String command = parts[0];

        try {
            switch (command) {
                case "LOGIN":
                    handleLogin(parts);
                    break;
                    
                case "REGISTER":
                    handleRegister(parts);
                    break;
                    
                case "LOGOUT":
                    handleLogout();
                    break;
                    
                case "GET_ONLINE_USERS":
                    handleGetOnlineUsers();
                    break;
                    
                case "GET_LEADERBOARD":
                    handleGetLeaderboard(parts);
                    break;
                    
                case "CREATE_ROOM":
                    handleCreateRoom();
                    break;
                    
                case "JOIN_ROOM":
                    handleJoinRoom(parts);
                    break;
                    
                case "LEAVE_ROOM":
                    handleLeaveRoom();
                    break;
                    
                case "READY":
                    handleReady(parts);
                    break;
                    
                case "UNREADY":
                    handleUnready(parts);
                    break;
                    
                case "INVITE_PLAYER":
                    handleInvitePlayer(parts);
                    break;
                    
                case "RESPOND_INVITATION":
                    handleRespondInvitation(parts);
                    break;
                    
                case "GET_PENDING_INVITATIONS":
                    handleGetPendingInvitations();
                    break;
                    
                case "CHAT":
                    handleChat(parts);
                    break;
                    
                case "START_SESSION":
                    handleStartSession(parts);
                    break;
                    
                case "SAVE_SCORE":
                    handleSaveScore(parts);
                    break;
                    
                case "GET_HISTORY":
                    handleGetHistory(parts);
                    break;
                    
                case "GET_SESSION_DETAILS":
                    handleGetSessionDetails(parts);
                    break;
                    
                default:
                    System.out.println("⚠️ Unknown command: " + command);
            }
        } catch (Exception e) {
            System.err.println("❌ Error handling command " + command + ": " + e.getMessage());
            e.printStackTrace();
            sendMessage("ERROR:" + command + ":" + e.getMessage());
        }
    }

    // ==================== AUTHENTICATION ====================
    
    private void handleLogin(String[] parts) {
        if (parts.length < 3) {
            sendMessage("LOGIN_FAIL:Invalid format");
            return;
        }
        
        String loginUsername = parts[1];
        String password = parts[2];
        
        int loginUserId = DBConnection.loginUser(loginUsername, password);
        
        if (loginUserId != -1) {
            this.userId = loginUserId;
            this.username = loginUsername;
            
            Server.registerClient(userId, this);
            
            sendMessage("LOGIN_SUCCESS:" + userId + ":" + username);
            System.out.println("✅ User " + username + " logged in (id=" + userId + ")");
            
            // Send pending invitations
            List<Map<String, Object>> invitations = DBConnection.getPendingInvitations(userId);
            for (Map<String, Object> inv : invitations) {
                String invMsg = "ROOM_INVITATION:" + inv.get("id") + ":" + 
                               inv.get("room_code") + ":" + inv.get("from_user") + ":" + 
                               inv.get("room_id");
                sendMessage(invMsg);
            }
        } else {
            sendMessage("LOGIN_FAIL:Invalid credentials");
        }
    }
    
    private void handleRegister(String[] parts) {
        if (parts.length < 3) {
            sendMessage("REGISTER_FAIL:Invalid format");
            return;
        }
        
        String regUsername = parts[1];
        String regPassword = parts[2];
        
        if (DBConnection.registerUser(regUsername, regPassword)) {
            sendMessage("REGISTER_SUCCESS:" + regUsername);
        } else {
            sendMessage("REGISTER_FAIL:Username already exists");
        }
    }
    
    private void handleLogout() {
        cleanup();
    }

    // ==================== USER LIST ====================
    
    private void handleGetOnlineUsers() {
        List<Map<String, Object>> users = DBConnection.getOnlineUsers();
        
        StringBuilder sb = new StringBuilder("ONLINE_USERS:");
        for (int i = 0; i < users.size(); i++) {
            Map<String, Object> user = users.get(i);
            
            // Don't include self
            if ((int)user.get("id") == this.userId) continue;
            
            sb.append(user.get("id"))
              .append(",")
              .append(user.get("username"))
              .append(",")
              .append(user.get("current_room_id") != null ? user.get("current_room_id") : "null");
            
            if (i < users.size() - 1) {
                sb.append(";");
            }
        }
        
        sendMessage(sb.toString());
    }
    
    private void handleGetLeaderboard(String[] parts) {
        int limit = 10;
        if (parts.length > 1) {
            try {
                limit = Integer.parseInt(parts[1]);
            } catch (NumberFormatException e) {
                limit = 10;
            }
        }
        
        List<String[]> leaderboard = DBConnection.getLeaderboard(limit);
        
        StringBuilder sb = new StringBuilder("LEADERBOARD:");
        for (int i = 0; i < leaderboard.size(); i++) {
            String[] row = leaderboard.get(i);
            sb.append(row[0]).append(":").append(row[1]);
            if (i < leaderboard.size() - 1) {
                sb.append(";");
            }
        }
        
        sendMessage(sb.toString());
    }

    // ==================== ROOM MANAGEMENT ====================
    
    private void handleCreateRoom() {
        int roomId = DBConnection.createRoom(userId);
        
        if (roomId != -1) {
            Map<String, Object> room = DBConnection.getRoomByCode(
                DBConnection.getRoomMembers(roomId).get(0).get("username").toString()
            );
            
            // Get actual room data
            String sql = "SELECT room_code FROM rooms WHERE id = ?";
            String roomCode = null;
            try (java.sql.Connection conn = DBConnection.connect();
                 java.sql.PreparedStatement stmt = conn.prepareStatement(sql)) {
                stmt.setInt(1, roomId);
                java.sql.ResultSet rs = stmt.executeQuery();
                if (rs.next()) {
                    roomCode = rs.getString("room_code");
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
            
            this.currentRoomId = roomId;
            Server.addToRoom(roomId, this);
            
            sendMessage("ROOM_CREATED:" + roomId + ":" + roomCode);
            System.out.println("🏠 Room " + roomId + " (" + roomCode + ") created by " + username);
            
            // Broadcast updated online list
            Server.broadcastOnlineUsers();
        } else {
            sendMessage("ROOM_CREATE_FAIL:Could not create room");
        }
    }
    
    private void handleJoinRoom(String[] parts) {
        if (parts.length < 2) {
            sendMessage("JOIN_ROOM_FAIL:No room code provided");
            return;
        }
        
        String roomCode = parts[1];
        Map<String, Object> room = DBConnection.getRoomByCode(roomCode);
        
        if (room == null) {
            sendMessage("JOIN_ROOM_FAIL:Room not found");
            return;
        }
        
        int roomId = (int) room.get("id");
        
        if (DBConnection.joinRoom(roomId, userId)) {
            this.currentRoomId = roomId;
            Server.addToRoom(roomId, this);
            
            sendMessage("JOIN_ROOM_SUCCESS:" + roomId + ":" + roomCode);
            System.out.println("🚪 User " + username + " joined room " + roomId);
            
            // Broadcast updated online list
            Server.broadcastOnlineUsers();
        } else {
            sendMessage("JOIN_ROOM_FAIL:Room is full or error");
        }
    }
    
    private void handleLeaveRoom() {
        if (currentRoomId == null) {
            sendMessage("LEAVE_ROOM_FAIL:Not in a room");
            return;
        }
        
        // Check if host
        List<Map<String, Object>> members = DBConnection.getRoomMembers(currentRoomId);
        boolean isHost = false;
        for (Map<String, Object> m : members) {
            if ((int)m.get("id") == userId) {
                isHost = (boolean)m.get("is_host");
                break;
            }
        }
        
        if (DBConnection.leaveRoom(currentRoomId, userId)) {
            int roomId = currentRoomId;
            
            if (isHost) {
                Server.closeRoom(roomId);
            } else {
                Server.removeFromRoom(roomId, this);
            }
            
            this.currentRoomId = null;
            sendMessage("LEAVE_ROOM_SUCCESS");
            
            // Broadcast updated online list
            Server.broadcastOnlineUsers();
        } else {
            sendMessage("LEAVE_ROOM_FAIL:Error leaving room");
        }
    }
    
    private void handleReady(String[] parts) {
        if (currentRoomId == null) {
            sendMessage("READY_FAIL:Not in a room");
            return;
        }
        
        DBConnection.setReadyStatus(currentRoomId, userId, true);
        Server.broadcastRoomMembers(currentRoomId);
        
        // Check if all ready
        if (DBConnection.allPlayersReady(currentRoomId)) {
            Server.startGameForRoom(currentRoomId);
        }
    }
    
    private void handleUnready(String[] parts) {
        if (currentRoomId == null) {
            sendMessage("UNREADY_FAIL:Not in a room");
            return;
        }
        
        DBConnection.setReadyStatus(currentRoomId, userId, false);
        Server.broadcastRoomMembers(currentRoomId);
    }

    // ==================== INVITATION ====================
    
    private void handleInvitePlayer(String[] parts) {
        if (parts.length < 2) {
            sendMessage("INVITE_FAIL:Invalid format");
            return;
        }
        
        if (currentRoomId == null) {
            sendMessage("INVITE_FAIL:Not in a room");
            return;
        }
        
        int toUserId;
        try {
            toUserId = Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            sendMessage("INVITE_FAIL:Invalid user ID");
            return;
        }
        
        // Get room code
        String roomCode = null;
        try (java.sql.Connection conn = DBConnection.connect();
             java.sql.PreparedStatement stmt = conn.prepareStatement("SELECT room_code FROM rooms WHERE id = ?")) {
            stmt.setInt(1, currentRoomId);
            java.sql.ResultSet rs = stmt.executeQuery();
            if (rs.next()) {
                roomCode = rs.getString("room_code");
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        
        int invitationId = DBConnection.createInvitation(currentRoomId, userId, toUserId);
        
        if (invitationId != -1) {
            Server.sendInvitation(invitationId, toUserId, username, roomCode, currentRoomId);
            sendMessage("INVITE_SUCCESS:" + toUserId);
        } else {
            sendMessage("INVITE_FAIL:Could not create invitation");
        }
    }
    
    private void handleRespondInvitation(String[] parts) {
        if (parts.length < 3) {
            sendMessage("RESPOND_INVITATION_FAIL:Invalid format");
            return;
        }
        
        int invitationId;
        boolean accept;
        
        try {
            invitationId = Integer.parseInt(parts[1]);
            accept = Boolean.parseBoolean(parts[2]);
        } catch (Exception e) {
            sendMessage("RESPOND_INVITATION_FAIL:Invalid data");
            return;
        }
        
        if (DBConnection.respondToInvitation(invitationId, accept)) {
            if (accept) {
                // Get room ID from invitation
                String sql = "SELECT room_id, room_code FROM room_invitations i " +
                           "JOIN rooms r ON i.room_id = r.id WHERE i.id = ?";
                try (java.sql.Connection conn = DBConnection.connect();
                     java.sql.PreparedStatement stmt = conn.prepareStatement(sql)) {
                    stmt.setInt(1, invitationId);
                    java.sql.ResultSet rs = stmt.executeQuery();
                    if (rs.next()) {
                        int roomId = rs.getInt("room_id");
                        String roomCode = rs.getString("room_code");
                        
                        this.currentRoomId = roomId;
                        Server.addToRoom(roomId, this);
                        
                        sendMessage("INVITATION_ACCEPTED:" + roomId + ":" + roomCode);
                        Server.broadcastOnlineUsers();
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                }
            } else {
                sendMessage("INVITATION_REJECTED");
            }
        } else {
            sendMessage("RESPOND_INVITATION_FAIL:Could not respond");
        }
    }
    
    private void handleGetPendingInvitations() {
        List<Map<String, Object>> invitations = DBConnection.getPendingInvitations(userId);
        
        for (Map<String, Object> inv : invitations) {
            String invMsg = "ROOM_INVITATION:" + inv.get("id") + ":" + 
                           inv.get("room_code") + ":" + inv.get("from_user") + ":" + 
                           inv.get("room_id");
            sendMessage(invMsg);
        }
    }

    // ==================== CHAT ====================
    
    private void handleChat(String[] parts) {
        if (parts.length < 2) return;
        
        if (currentRoomId == null) {
            sendMessage("CHAT_FAIL:Not in a room");
            return;
        }
        
        String message = parts[1];
        
        // Save to database
        DBConnection.saveMessage(currentRoomId, userId, message);
        
        // Broadcast to room
        Server.broadcastChatMessage(currentRoomId, username, message);
    }

    // ==================== GAME SESSION ====================
    
    private void handleStartSession(String[] parts) {
        if (parts.length < 2) {
            sendMessage("SESSION_FAIL:Invalid format");
            return;
        }
        
        String gameType = parts[1];  // "single" or "multiplayer"
        Integer roomId = null;
        
        if ("multiplayer".equals(gameType) && currentRoomId != null) {
            roomId = currentRoomId;
        }
        
        int sessionId = DBConnection.createGameSession(gameType, roomId);
        
        if (sessionId != -1) {
            this.currentSessionId = sessionId;
            sendMessage("SESSION_CREATED:" + sessionId);
            System.out.println("🎮 Session " + sessionId + " created for " + username);
        } else {
            sendMessage("SESSION_FAIL:Could not create session");
        }
    }
    
    private void handleSaveScore(String[] parts) {
        if (parts.length < 2) {
            sendMessage("SAVE_SCORE_FAIL:Invalid format");
            return;
        }
        
        int score;
        try {
            score = Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            sendMessage("SAVE_SCORE_FAIL:Invalid score");
            return;
        }
        
        // Use currentSessionId or create new single session
        int sessionId = currentSessionId != null ? currentSessionId : 
                       DBConnection.createGameSession("single", null);
        
        if (sessionId != -1) {
            DBConnection.saveScore(sessionId, userId, score);
            sendMessage("SAVE_SCORE_SUCCESS");
            System.out.println("💾 Score " + score + " saved for " + username);
        } else {
            sendMessage("SAVE_SCORE_FAIL:Could not save score");
        }
    }

    // ==================== HISTORY ====================
    
    private void handleGetHistory(String[] parts) {
        if (parts.length < 3) {
            sendMessage("HISTORY_FAIL:Invalid format");
            return;
        }
        
        String gameType = parts[1];
        int limit;
        
        try {
            limit = Integer.parseInt(parts[2]);
        } catch (NumberFormatException e) {
            limit = 50;
        }
        
        List<Map<String, Object>> history = DBConnection.getUserHistory(userId, gameType, limit);
        
        StringBuilder sb = new StringBuilder("HISTORY:" + gameType + ":");
        for (int i = 0; i < history.size(); i++) {
            Map<String, Object> record = history.get(i);
            sb.append(record.get("session_id"))
              .append(",")
              .append(record.get("started_at"))
              .append(",")
              .append(record.get("score"))
              .append(",")
              .append(record.get("room_code") != null ? record.get("room_code") : "null");
            
            if (i < history.size() - 1) {
                sb.append(";");
            }
        }
        
        sendMessage(sb.toString());
    }
    
    private void handleGetSessionDetails(String[] parts) {
        if (parts.length < 2) {
            sendMessage("SESSION_DETAILS_FAIL:Invalid format");
            return;
        }
        
        int sessionId;
        try {
            sessionId = Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            sendMessage("SESSION_DETAILS_FAIL:Invalid session ID");
            return;
        }
        
        List<Map<String, Object>> details = DBConnection.getSessionDetails(sessionId);
        
        StringBuilder sb = new StringBuilder("SESSION_DETAILS:");
        for (int i = 0; i < details.size(); i++) {
            Map<String, Object> player = details.get(i);
            sb.append(player.get("username"))
              .append(",")
              .append(player.get("score"));
            
            if (i < details.size() - 1) {
                sb.append(";");
            }
        }
        
        sendMessage(sb.toString());
    }

    // ==================== UTILITY ====================
    
    public void sendMessage(String msg) {
        if (out != null) {
            out.println(msg);
        }
    }
    
    private void cleanup() {
        running = false;
        
        if (userId != -1) {
            Server.unregisterClient(userId);
        }
        
        try {
            if (in != null) in.close();
            if (out != null) out.close();
            if (socket != null) socket.close();
        } catch (IOException e) {
            System.err.println("❌ Cleanup error: " + e.getMessage());
        }
        
        System.out.println("🔌 Client disconnected: " + username);
    }
}
