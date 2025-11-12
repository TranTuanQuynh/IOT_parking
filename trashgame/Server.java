
package trashgame;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

public class Server {
    private static final int PORT = 12345;
    
    // Map roomId -> List<ClientHandler>
    private static Map<Integer, List<ClientHandler>> rooms = new ConcurrentHashMap<>();
    
    // Map userId -> ClientHandler (để tìm client theo userId)
    private static Map<Integer, ClientHandler> onlineClients = new ConcurrentHashMap<>();
    
    // Cleanup thread cho expired invitations
    private static ScheduledExecutorService cleanupScheduler = Executors.newScheduledThreadPool(1);
    
    public static void main(String[] args) {
        // Start cleanup task (every 10 seconds)
        cleanupScheduler.scheduleAtFixedRate(() -> {
            DBConnection.cleanupExpiredInvitations();
        }, 10, 10, TimeUnit.SECONDS);
        
        try (ServerSocket serverSocket = new ServerSocket(PORT)) {
            System.out.println("✅ Server running on port " + PORT);
            System.out.println("⏰ Invitation cleanup task started");

            while (true) {
                Socket socket = serverSocket.accept();
                System.out.println("🔗 New client connected: " + socket.getInetAddress());
                
                ClientHandler handler = new ClientHandler(socket);
                handler.start();
            }
        } catch (IOException e) {
            System.err.println("❌ Server error: " + e.getMessage());
            e.printStackTrace();
        } finally {
            cleanupScheduler.shutdown();
        }
    }

    // ==================== ROOM MANAGEMENT ====================
    
    public static synchronized void addToRoom(int roomId, ClientHandler client) {
        rooms.putIfAbsent(roomId, new CopyOnWriteArrayList<>());
        List<ClientHandler> roomClients = rooms.get(roomId);
        
        if (!roomClients.contains(client)) {
            roomClients.add(client);
            System.out.println("➕ Added user " + client.getUsername() + " to room " + roomId);
        }
        
        // Broadcast updated member list
        broadcastRoomMembers(roomId);
        
        // Send room chat history
        sendChatHistory(roomId, client);
    }
    
    public static synchronized void removeFromRoom(int roomId, ClientHandler client) {
        List<ClientHandler> roomClients = rooms.get(roomId);
        if (roomClients != null) {
            roomClients.remove(client);
            System.out.println("➖ Removed user " + client.getUsername() + " from room " + roomId);
            
            if (roomClients.isEmpty()) {
                rooms.remove(roomId);
                System.out.println("🗑️ Room " + roomId + " removed (empty)");
            } else {
                broadcastRoomMembers(roomId);
            }
        }
    }
    
    public static synchronized void closeRoom(int roomId) {
        List<ClientHandler> roomClients = rooms.get(roomId);
        if (roomClients != null) {
            // Notify all clients
            for (ClientHandler client : roomClients) {
                client.sendMessage("ROOM_CLOSED");
                DBConnection.setUserCurrentRoom(client.getUserId(), null);
            }
            
            rooms.remove(roomId);
            System.out.println("🚪 Room " + roomId + " closed by host");
        }
    }

    // ==================== BROADCAST METHODS ====================
    
    public static void broadcastRoomMembers(int roomId) {
        List<ClientHandler> roomClients = rooms.get(roomId);
        if (roomClients == null || roomClients.isEmpty()) return;
        
        List<Map<String, Object>> members = DBConnection.getRoomMembers(roomId);
        
        StringBuilder sb = new StringBuilder("ROOM_MEMBERS:");
        for (int i = 0; i < members.size(); i++) {
            Map<String, Object> m = members.get(i);
            sb.append(m.get("username"))
              .append(",")
              .append(m.get("is_host"))
              .append(",")
              .append(m.get("is_ready"));
            
            if (i < members.size() - 1) {
                sb.append(";");
            }
        }
        
        String message = sb.toString();
        System.out.println("📊 Broadcasting to room " + roomId + ": " + message);
        
        for (ClientHandler client : roomClients) {
            client.sendMessage(message);
        }
    }
    
    public static void broadcastToRoom(int roomId, String message) {
        List<ClientHandler> roomClients = rooms.get(roomId);
        if (roomClients == null) return;
        
        for (ClientHandler client : roomClients) {
            client.sendMessage(message);
        }
    }
    
    public static void broadcastOnlineUsers() {
        List<Map<String, Object>> onlineUsers = DBConnection.getOnlineUsers();
        
        StringBuilder sb = new StringBuilder("ONLINE_USERS:");
        for (int i = 0; i < onlineUsers.size(); i++) {
            Map<String, Object> user = onlineUsers.get(i);
            sb.append(user.get("id"))
              .append(",")
              .append(user.get("username"))
              .append(",")
              .append(user.get("current_room_id") != null ? user.get("current_room_id") : "null");
            
            if (i < onlineUsers.size() - 1) {
                sb.append(";");
            }
        }
        
        String message = sb.toString();
        
        // Send to all online clients
        for (ClientHandler client : onlineClients.values()) {
            client.sendMessage(message);
        }
    }

    // ==================== CLIENT MANAGEMENT ====================
    
    public static synchronized void registerClient(int userId, ClientHandler client) {
        onlineClients.put(userId, client);
        DBConnection.setUserOnline(userId, true);
        System.out.println("👤 User " + userId + " (" + client.getUsername() + ") registered as online");
        
        // Broadcast updated online list
        broadcastOnlineUsers();
    }
    
    public static synchronized void unregisterClient(int userId) {
        ClientHandler client = onlineClients.remove(userId);
        if (client != null) {
            DBConnection.setUserOnline(userId, false);
            DBConnection.setUserCurrentRoom(userId, null);
            System.out.println("👤 User " + userId + " (" + client.getUsername() + ") went offline");
            
            // Remove from any room
            Integer currentRoomId = client.getCurrentRoomId();
            if (currentRoomId != null) {
                // Check if host
                List<Map<String, Object>> members = DBConnection.getRoomMembers(currentRoomId);
                boolean isHost = false;
                for (Map<String, Object> m : members) {
                    if ((int)m.get("id") == userId) {
                        isHost = (boolean)m.get("is_host");
                        break;
                    }
                }
                
                if (isHost) {
                    DBConnection.leaveRoom(currentRoomId, userId);
                    closeRoom(currentRoomId);
                } else {
                    DBConnection.leaveRoom(currentRoomId, userId);
                    removeFromRoom(currentRoomId, client);
                }
            }
            
            broadcastOnlineUsers();
        }
    }
    
    public static ClientHandler getClientByUserId(int userId) {
        return onlineClients.get(userId);
    }

    // ==================== INVITATION ====================
    
    public static void sendInvitation(int invitationId, int toUserId, String fromUsername, String roomCode, int roomId) {
        ClientHandler targetClient = onlineClients.get(toUserId);
        if (targetClient != null) {
            String message = "ROOM_INVITATION:" + invitationId + ":" + roomCode + ":" + fromUsername + ":" + roomId;
            targetClient.sendMessage(message);
            System.out.println("✉️ Sent invitation " + invitationId + " to user " + toUserId);
        } else {
            System.out.println("⚠️ User " + toUserId + " is offline, cannot send invitation");
        }
    }

    // ==================== CHAT ====================
    
    public static void broadcastChatMessage(int roomId, String username, String message) {
        String chatMsg = "CHAT:" + username + ":" + message;
        broadcastToRoom(roomId, chatMsg);
        System.out.println("💬 Chat in room " + roomId + " - " + username + ": " + message);
    }
    
    public static void sendChatHistory(int roomId, ClientHandler client) {
        List<Map<String, Object>> chatHistory = DBConnection.getRoomChat(roomId, 50);
        
        // Send in reverse order (oldest first)
        Collections.reverse(chatHistory);
        
        for (Map<String, Object> msg : chatHistory) {
            String chatMsg = "CHAT:" + msg.get("username") + ":" + msg.get("message");
            client.sendMessage(chatMsg);
        }
    }

    // ==================== GAME SESSION ====================
    
    public static void startGameForRoom(int roomId) {
        // Create multiplayer session
        int sessionId = DBConnection.createGameSession("multiplayer", roomId);
        
        if (sessionId != -1) {
            // Update room status
            broadcastToRoom(roomId, "START_GAME:" + sessionId);
            System.out.println("🎮 Game started for room " + roomId + " (session " + sessionId + ")");
        }
    }
}
