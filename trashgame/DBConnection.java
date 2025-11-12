
package trashgame;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;

public class DBConnection {
    private static final String URL = "jdbc:mysql://localhost:3306/trashgame_db?useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true";
    private static final String USER = "root";
    private static final String PASS = "";

    // ==================== CONNECTION MANAGEMENT ====================
    
    public static Connection connect() {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
            Connection conn = DriverManager.getConnection(URL, USER, PASS);
            return conn;
        } catch (Exception e) {
            System.err.println("❌ Database connection error: " + e.getMessage());
            e.printStackTrace();
        }
        return null;
    }

    // ==================== USER MANAGEMENT ====================
    
    public static int loginUser(String username, String password) {
        String sql = "SELECT id FROM users WHERE username = ? AND password = ?";
        try (Connection conn = connect();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            
            stmt.setString(1, username.trim());
            stmt.setString(2, password.trim());
            
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) {
                int userId = rs.getInt("id");
                setUserOnline(userId, true);
                System.out.println("✅ Login success: " + username + " (id=" + userId + ")");
                return userId;
            }
        } catch (SQLException e) {
            System.err.println("❌ Login error: " + e.getMessage());
        }
        return -1;
    }
    
    public static boolean registerUser(String username, String password) {
        String checkSql = "SELECT id FROM users WHERE username = ?";
        String insertSql = "INSERT INTO users (username, password) VALUES (?, ?)";
        
        try (Connection conn = connect();
             PreparedStatement checkStmt = conn.prepareStatement(checkSql);
             PreparedStatement insertStmt = conn.prepareStatement(insertSql)) {
            
            checkStmt.setString(1, username.trim());
            ResultSet rs = checkStmt.executeQuery();
            if (rs.next()) {
                System.out.println("❌ Username exists: " + username);
                return false;
            }
            
            insertStmt.setString(1, username.trim());
            insertStmt.setString(2, password.trim());
            int rows = insertStmt.executeUpdate();
            
            if (rows > 0) {
                System.out.println("✅ Register success: " + username);
                return true;
            }
        } catch (SQLException e) {
            System.err.println("❌ Register error: " + e.getMessage());
        }
        return false;
    }
    
    public static void setUserOnline(int userId, boolean online) {
        String sql = "UPDATE users SET is_online = ? WHERE id = ?";
        try (Connection conn = connect();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            
            stmt.setBoolean(1, online);
            stmt.setInt(2, userId);
            stmt.executeUpdate();
            
            System.out.println("🔄 User " + userId + " online status: " + online);
        } catch (SQLException e) {
            System.err.println("❌ Set online error: " + e.getMessage());
        }
    }
    
    public static void setUserCurrentRoom(int userId, Integer roomId) {
        String sql = "UPDATE users SET current_room_id = ? WHERE id = ?";
        try (Connection conn = connect();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            
            if (roomId == null) {
                stmt.setNull(1, Types.INTEGER);
            } else {
                stmt.setInt(1, roomId);
            }
            stmt.setInt(2, userId);
            stmt.executeUpdate();
            
            System.out.println("🔄 User " + userId + " current room: " + roomId);
        } catch (SQLException e) {
            System.err.println("❌ Set room error: " + e.getMessage());
        }
    }
    
    public static List<Map<String, Object>> getOnlineUsers() {
        List<Map<String, Object>> users = new ArrayList<>();
        String sql = "SELECT id, username, current_room_id FROM v_online_users";
        
        try (Connection conn = connect();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            
            while (rs.next()) {
                Map<String, Object> user = new HashMap<>();
                user.put("id", rs.getInt("id"));
                user.put("username", rs.getString("username"));
                user.put("current_room_id", rs.getObject("current_room_id"));
                users.add(user);
            }
        } catch (SQLException e) {
            System.err.println("❌ Get online users error: " + e.getMessage());
        }
        return users;
    }

    // ==================== ROOM MANAGEMENT ====================
    
    public static String generateRoomCode() {
        String sql = "CALL generate_room_code(@code)";
        String getCode = "SELECT @code AS code";
        
        try (Connection conn = connect();
             Statement stmt = conn.createStatement()) {
            
            stmt.execute(sql);
            ResultSet rs = stmt.executeQuery(getCode);
            
            if (rs.next()) {
                String code = rs.getString("code");
                System.out.println("🎲 Generated room code: " + code);
                return code;
            }
        } catch (SQLException e) {
            System.err.println("❌ Generate room code error: " + e.getMessage());
        }
        return null;
    }
    
    public static int createRoom(int userId) {
        String roomCode = generateRoomCode();
        if (roomCode == null) return -1;
        
        String insertRoom = "INSERT INTO rooms (room_code, created_by) VALUES (?, ?)";
        String insertMember = "INSERT INTO room_members (room_id, user_id, is_host) VALUES (?, ?, TRUE)";
        
        Connection conn = null;
        try {
            conn = connect();
            conn.setAutoCommit(false);
            
            // Insert room
            PreparedStatement roomStmt = conn.prepareStatement(insertRoom, Statement.RETURN_GENERATED_KEYS);
            roomStmt.setString(1, roomCode);
            roomStmt.setInt(2, userId);
            roomStmt.executeUpdate();
            
            ResultSet rs = roomStmt.getGeneratedKeys();
            if (!rs.next()) {
                conn.rollback();
                return -1;
            }
            
            int roomId = rs.getInt(1);
            
            // Add creator as member
            PreparedStatement memberStmt = conn.prepareStatement(insertMember);
            memberStmt.setInt(1, roomId);
            memberStmt.setInt(2, userId);
            memberStmt.executeUpdate();
            
            // Update user's current room
            setUserCurrentRoom(userId, roomId);
            
            conn.commit();
            System.out.println("✅ Room created: " + roomCode + " (id=" + roomId + ") by user " + userId);
            return roomId;
            
        } catch (SQLException e) {
            if (conn != null) {
                try { conn.rollback(); } catch (SQLException ex) {}
            }
            System.err.println("❌ Create room error: " + e.getMessage());
        } finally {
            if (conn != null) {
                try { 
                    conn.setAutoCommit(true);
                    conn.close(); 
                } catch (SQLException e) {}
            }
        }
        return -1;
    }
    
    public static Map<String, Object> getRoomByCode(String roomCode) {
        String sql = "SELECT r.id, r.room_code, r.status, r.max_players, r.created_by, " +
                     "u.username AS host_name FROM rooms r " +
                     "JOIN users u ON r.created_by = u.id " +
                     "WHERE r.room_code = ? AND r.is_active = TRUE";
        
        try (Connection conn = connect();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            
            stmt.setString(1, roomCode);
            ResultSet rs = stmt.executeQuery();
            
            if (rs.next()) {
                Map<String, Object> room = new HashMap<>();
                room.put("id", rs.getInt("id"));
                room.put("room_code", rs.getString("room_code"));
                room.put("status", rs.getString("status"));
                room.put("max_players", rs.getInt("max_players"));
                room.put("created_by", rs.getInt("created_by"));
                room.put("host_name", rs.getString("host_name"));
                return room;
            }
        } catch (SQLException e) {
            System.err.println("❌ Get room error: " + e.getMessage());
        }
        return null;
    }
    
    public static boolean joinRoom(int roomId, int userId) {
        String checkSql = "SELECT COUNT(*) AS count FROM room_members WHERE room_id = ?";
        String checkMaxSql = "SELECT max_players FROM rooms WHERE id = ?";
        String insertSql = "INSERT IGNORE INTO room_members (room_id, user_id) VALUES (?, ?)";
        
        try (Connection conn = connect()) {
            // Check current player count
            PreparedStatement checkStmt = conn.prepareStatement(checkSql);
            checkStmt.setInt(1, roomId);
            ResultSet rs1 = checkStmt.executeQuery();
            rs1.next();
            int currentPlayers = rs1.getInt("count");
            
            // Check max players
            PreparedStatement maxStmt = conn.prepareStatement(checkMaxSql);
            maxStmt.setInt(1, roomId);
            ResultSet rs2 = maxStmt.executeQuery();
            rs2.next();
            int maxPlayers = rs2.getInt("max_players");
            
            if (currentPlayers >= maxPlayers) {
                System.out.println("❌ Room full: " + roomId);
                return false;
            }
            
            // Join room
            PreparedStatement insertStmt = conn.prepareStatement(insertSql);
            insertStmt.setInt(1, roomId);
            insertStmt.setInt(2, userId);
            int rows = insertStmt.executeUpdate();
            
            if (rows > 0) {
                setUserCurrentRoom(userId, roomId);
                System.out.println("✅ User " + userId + " joined room " + roomId);
                return true;
            }
            
        } catch (SQLException e) {
            System.err.println("❌ Join room error: " + e.getMessage());
        }
        return false;
    }
    
    public static boolean leaveRoom(int roomId, int userId) {
        String checkHost = "SELECT is_host FROM room_members WHERE room_id = ? AND user_id = ?";
        String deleteMember = "DELETE FROM room_members WHERE room_id = ? AND user_id = ?";
        String deleteAllMembers = "DELETE FROM room_members WHERE room_id = ?";
        String deactivateRoom = "UPDATE rooms SET is_active = FALSE WHERE id = ?";
        
        Connection conn = null;
        try {
            conn = connect();
            conn.setAutoCommit(false);
            
            // Check if user is host
            PreparedStatement checkStmt = conn.prepareStatement(checkHost);
            checkStmt.setInt(1, roomId);
            checkStmt.setInt(2, userId);
            ResultSet rs = checkStmt.executeQuery();
            
            boolean isHost = false;
            if (rs.next()) {
                isHost = rs.getBoolean("is_host");
            }
            
            if (isHost) {
                // Host leaves - close room
                PreparedStatement deleteAllStmt = conn.prepareStatement(deleteAllMembers);
                deleteAllStmt.setInt(1, roomId);
                deleteAllStmt.executeUpdate();
                
                PreparedStatement deactivateStmt = conn.prepareStatement(deactivateRoom);
                deactivateStmt.setInt(1, roomId);
                deactivateStmt.executeUpdate();
                
                System.out.println("🚪 Host left, room " + roomId + " closed");
            } else {
                // Regular member leaves
                PreparedStatement deleteStmt = conn.prepareStatement(deleteMember);
                deleteStmt.setInt(1, roomId);
                deleteStmt.setInt(2, userId);
                deleteStmt.executeUpdate();
                
                System.out.println("🚪 User " + userId + " left room " + roomId);
            }
            
            setUserCurrentRoom(userId, null);
            conn.commit();
            return true;
            
        } catch (SQLException e) {
            if (conn != null) {
                try { conn.rollback(); } catch (SQLException ex) {}
            }
            System.err.println("❌ Leave room error: " + e.getMessage());
        } finally {
            if (conn != null) {
                try { 
                    conn.setAutoCommit(true);
                    conn.close(); 
                } catch (SQLException e) {}
            }
        }
        return false;
    }
    
    public static List<Map<String, Object>> getRoomMembers(int roomId) {
        List<Map<String, Object>> members = new ArrayList<>();
        String sql = "SELECT u.id, u.username, rm.is_host, rm.is_ready " +
                     "FROM room_members rm " +
                     "JOIN users u ON rm.user_id = u.id " +
                     "WHERE rm.room_id = ?";
        
        try (Connection conn = connect();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            
            stmt.setInt(1, roomId);
            ResultSet rs = stmt.executeQuery();
            
            while (rs.next()) {
                Map<String, Object> member = new HashMap<>();
                member.put("id", rs.getInt("id"));
                member.put("username", rs.getString("username"));
                member.put("is_host", rs.getBoolean("is_host"));
                member.put("is_ready", rs.getBoolean("is_ready"));
                members.add(member);
            }
        } catch (SQLException e) {
            System.err.println("❌ Get room members error: " + e.getMessage());
        }
        return members;
    }
    
    public static void setReadyStatus(int roomId, int userId, boolean ready) {
        String sql = "UPDATE room_members SET is_ready = ? WHERE room_id = ? AND user_id = ?";
        try (Connection conn = connect();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            
            stmt.setBoolean(1, ready);
            stmt.setInt(2, roomId);
            stmt.setInt(3, userId);
            stmt.executeUpdate();
            
            System.out.println("🔄 User " + userId + " ready status: " + ready);
        } catch (SQLException e) {
            System.err.println("❌ Set ready error: " + e.getMessage());
        }
    }
    
    public static boolean allPlayersReady(int roomId) {
        String sql = "SELECT COUNT(*) AS total, SUM(CASE WHEN is_ready = TRUE THEN 1 ELSE 0 END) AS ready " +
                     "FROM room_members WHERE room_id = ?";
        
        try (Connection conn = connect();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            
            stmt.setInt(1, roomId);
            ResultSet rs = stmt.executeQuery();
            
            if (rs.next()) {
                int total = rs.getInt("total");
                int ready = rs.getInt("ready");
                return total > 0 && total == ready;
            }
        } catch (SQLException e) {
            System.err.println("❌ Check ready error: " + e.getMessage());
        }
        return false;
    }

    // ==================== INVITATION MANAGEMENT ====================
    
    public static int createInvitation(int roomId, int fromUserId, int toUserId) {
        String sql = "INSERT INTO room_invitations (room_id, from_user_id, to_user_id, expires_at) " +
                     "VALUES (?, ?, ?, DATE_ADD(NOW(), INTERVAL 30 SECOND))";
        
        try (Connection conn = connect();
             PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            
            stmt.setInt(1, roomId);
            stmt.setInt(2, fromUserId);
            stmt.setInt(3, toUserId);
            stmt.executeUpdate();
            
            ResultSet rs = stmt.getGeneratedKeys();
            if (rs.next()) {
                int invId = rs.getInt(1);
                System.out.println("✉️ Invitation created: " + invId);
                return invId;
            }
        } catch (SQLException e) {
            System.err.println("❌ Create invitation error: " + e.getMessage());
        }
        return -1;
    }
    
    public static boolean respondToInvitation(int invitationId, boolean accept) {
        String updateInv = "UPDATE room_invitations SET status = ?, responded_at = NOW() WHERE id = ? AND status = 'pending'";
        String getInvSql = "SELECT room_id, to_user_id FROM room_invitations WHERE id = ?";
        
        Connection conn = null;
        try {
            conn = connect();
            conn.setAutoCommit(false);
            
            // Update invitation
            PreparedStatement updateStmt = conn.prepareStatement(updateInv);
            updateStmt.setString(1, accept ? "accepted" : "rejected");
            updateStmt.setInt(2, invitationId);
            int rows = updateStmt.executeUpdate();
            
            if (rows == 0) {
                conn.rollback();
                return false;
            }
            
            // If accepted, join room
            if (accept) {
                PreparedStatement getStmt = conn.prepareStatement(getInvSql);
                getStmt.setInt(1, invitationId);
                ResultSet rs = getStmt.executeQuery();
                
                if (rs.next()) {
                    int roomId = rs.getInt("room_id");
                    int userId = rs.getInt("to_user_id");
                    
                    if (!joinRoom(roomId, userId)) {
                        conn.rollback();
                        return false;
                    }
                }
            }
            
            conn.commit();
            System.out.println("✅ Invitation " + invitationId + " " + (accept ? "accepted" : "rejected"));
            return true;
            
        } catch (SQLException e) {
            if (conn != null) {
                try { conn.rollback(); } catch (SQLException ex) {}
            }
            System.err.println("❌ Respond invitation error: " + e.getMessage());
        } finally {
            if (conn != null) {
                try { 
                    conn.setAutoCommit(true);
                    conn.close(); 
                } catch (SQLException e) {}
            }
        }
        return false;
    }
    
    public static List<Map<String, Object>> getPendingInvitations(int userId) {
        String sql = "SELECT i.id, i.room_id, r.room_code, u.username AS from_user, i.expires_at " +
                     "FROM room_invitations i " +
                     "JOIN rooms r ON i.room_id = r.id " +
                     "JOIN users u ON i.from_user_id = u.id " +
                     "WHERE i.to_user_id = ? AND i.status = 'pending' AND i.expires_at > NOW()";
        
        List<Map<String, Object>> invitations = new ArrayList<>();
        try (Connection conn = connect();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            
            stmt.setInt(1, userId);
            ResultSet rs = stmt.executeQuery();
            
            while (rs.next()) {
                Map<String, Object> inv = new HashMap<>();
                inv.put("id", rs.getInt("id"));
                inv.put("room_id", rs.getInt("room_id"));
                inv.put("room_code", rs.getString("room_code"));
                inv.put("from_user", rs.getString("from_user"));
                inv.put("expires_at", rs.getTimestamp("expires_at"));
                invitations.add(inv);
            }
        } catch (SQLException e) {
            System.err.println("❌ Get invitations error: " + e.getMessage());
        }
        return invitations;
    }
    
    public static void cleanupExpiredInvitations() {
        String sql = "CALL cleanup_expired_invitations()";
        try (Connection conn = connect();
             Statement stmt = conn.createStatement()) {
            
            stmt.execute(sql);
            System.out.println("🧹 Expired invitations cleaned");
        } catch (SQLException e) {
            System.err.println("❌ Cleanup error: " + e.getMessage());
        }
    }

    // ==================== GAME SESSION & SCORE ====================
    
    public static int createGameSession(String gameType, Integer roomId) {
        String sql = "INSERT INTO game_sessions (game_type, room_id) VALUES (?, ?)";
        
        try (Connection conn = connect();
             PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            
            stmt.setString(1, gameType);
            if (roomId == null) {
                stmt.setNull(2, Types.INTEGER);
            } else {
                stmt.setInt(2, roomId);
            }
            stmt.executeUpdate();
            
            ResultSet rs = stmt.getGeneratedKeys();
            if (rs.next()) {
                int sessionId = rs.getInt(1);
                System.out.println("🎮 Game session created: " + sessionId);
                return sessionId;
            }
        } catch (SQLException e) {
            System.err.println("❌ Create session error: " + e.getMessage());
        }
        return -1;
    }
    
    public static void saveScore(int sessionId, int userId, int score) {
        String sql = "INSERT INTO game_scores (session_id, user_id, score) VALUES (?, ?, ?)";
        
        try (Connection conn = connect();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            
            stmt.setInt(1, sessionId);
            stmt.setInt(2, userId);
            stmt.setInt(3, score);
            stmt.executeUpdate();
            
            System.out.println("💾 Score saved: user=" + userId + ", score=" + score);
        } catch (SQLException e) {
            System.err.println("❌ Save score error: " + e.getMessage());
        }
    }
    
    public static List<String[]> getLeaderboard(int limit) {
        List<String[]> data = new ArrayList<>();
        String sql = "CALL get_leaderboard(?)";
        
        try (Connection conn = connect();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            
            stmt.setInt(1, limit);
            ResultSet rs = stmt.executeQuery();
            
            while (rs.next()) {
                String username = rs.getString("username");
                int score = rs.getInt("max_score");
                data.add(new String[]{username, String.valueOf(score)});
            }
        } catch (SQLException e) {
            System.err.println("❌ Leaderboard error: " + e.getMessage());
        }
        return data;
    }
    
    // ==================== HISTORY ====================
    
    public static List<Map<String, Object>> getUserHistory(int userId, String gameType, int limit) {
        List<Map<String, Object>> history = new ArrayList<>();
        String sql = "SELECT gs.id AS session_id, gs.game_type, gs.started_at, " +
                     "gscore.score, r.room_code " +
                     "FROM game_scores gscore " +
                     "JOIN game_sessions gs ON gscore.session_id = gs.id " +
                     "LEFT JOIN rooms r ON gs.room_id = r.id " +
                     "WHERE gscore.user_id = ? AND gs.game_type = ? " +
                     "ORDER BY gs.started_at DESC LIMIT ?";
        
        try (Connection conn = connect();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            
            stmt.setInt(1, userId);
            stmt.setString(2, gameType);
            stmt.setInt(3, limit);
            ResultSet rs = stmt.executeQuery();
            
            while (rs.next()) {
                Map<String, Object> record = new HashMap<>();
                record.put("session_id", rs.getInt("session_id"));
                record.put("game_type", rs.getString("game_type"));
                record.put("started_at", rs.getTimestamp("started_at"));
                record.put("score", rs.getInt("score"));
                record.put("room_code", rs.getString("room_code"));
                history.add(record);
            }
        } catch (SQLException e) {
            System.err.println("❌ Get history error: " + e.getMessage());
        }
        return history;
    }
    
    public static List<Map<String, Object>> getSessionDetails(int sessionId) {
        List<Map<String, Object>> details = new ArrayList<>();
        String sql = "SELECT u.username, gs.score, gs.played_at " +
                     "FROM game_scores gs " +
                     "JOIN users u ON gs.user_id = u.id " +
                     "WHERE gs.session_id = ? " +
                     "ORDER BY gs.score DESC";
        
        try (Connection conn = connect();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            
            stmt.setInt(1, sessionId);
            ResultSet rs = stmt.executeQuery();
            
            while (rs.next()) {
                Map<String, Object> player = new HashMap<>();
                player.put("username", rs.getString("username"));
                player.put("score", rs.getInt("score"));
                player.put("played_at", rs.getTimestamp("played_at"));
                details.add(player);
            }
        } catch (SQLException e) {
            System.err.println("❌ Get session details error: " + e.getMessage());
        }
        return details;
    }

    // ==================== CHAT ====================
    
    public static void saveMessage(int roomId, int userId, String message) {
        String sql = "INSERT INTO room_chat (room_id, user_id, message) VALUES (?, ?, ?)";
        
        try (Connection conn = connect();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            
            stmt.setInt(1, roomId);
            stmt.setInt(2, userId);
            stmt.setString(3, message);
            stmt.executeUpdate();
            
            System.out.println("💬 Chat saved: room=" + roomId + ", user=" + userId);
        } catch (SQLException e) {
            System.err.println("❌ Save chat error: " + e.getMessage());
        }
    }
    
    public static List<Map<String, Object>> getRoomChat(int roomId, int limit) {
        List<Map<String, Object>> messages = new ArrayList<>();
        String sql = "SELECT u.username, c.message, c.sent_at " +
                     "FROM room_chat c " +
                     "JOIN users u ON c.user_id = u.id " +
                     "WHERE c.room_id = ? " +
                     "ORDER BY c.sent_at DESC LIMIT ?";
        
        try (Connection conn = connect();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            
            stmt.setInt(1, roomId);
            stmt.setInt(2, limit);
            ResultSet rs = stmt.executeQuery();
            
            while (rs.next()) {
                Map<String, Object> msg = new HashMap<>();
                msg.put("username", rs.getString("username"));
                msg.put("message", rs.getString("message"));
                msg.put("sent_at", rs.getTimestamp("sent_at"));
                messages.add(msg);
            }
        } catch (SQLException e) {
            System.err.println("❌ Get chat error: " + e.getMessage());
        }
        return messages;
    }
}
