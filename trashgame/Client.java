
package trashgame;

import javax.swing.*;
import java.io.*;
import java.net.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public class Client {
    private Socket socket;
    private BufferedReader in;
    private PrintWriter out;
    private int userId;
    private String username;
    
    // Callbacks
    private LoginCallback loginCallback;
    private RegisterCallback registerCallback;
    private LeaderboardCallback leaderboardCallback;
    private RoomCallback roomCallback;
    private InvitationCallback invitationCallback;
    private ChatCallback chatCallback;
    private OnlineUsersCallback onlineUsersCallback;
    private HistoryCallback historyCallback;
    private SessionCallback sessionCallback;

    public Client(String host, int port) throws IOException {
        this.socket = new Socket(host, port);
        this.in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
        this.out = new PrintWriter(socket.getOutputStream(), true);

        new Thread(() -> {
            try {
                String msg;
                while ((msg = in.readLine()) != null) {
                    handleMessage(msg);
                }
            } catch (IOException e) {
                System.err.println("❌ Client read error: " + e.getMessage());
            }
        }).start();
    }

    // ==================== CALLBACK SETTERS ====================
    
    public void setLoginCallback(LoginCallback callback) {
        this.loginCallback = callback;
    }
    
    public void setRegisterCallback(RegisterCallback callback) {
        this.registerCallback = callback;
    }
    
    public void setLeaderboardCallback(LeaderboardCallback callback) {
        this.leaderboardCallback = callback;
    }
    
    public void setRoomCallback(RoomCallback callback) {
        this.roomCallback = callback;
    }
    
    public void setInvitationCallback(InvitationCallback callback) {
        this.invitationCallback = callback;
    }
    
    public void setChatCallback(ChatCallback callback) {
        this.chatCallback = callback;
    }
    
    public void setOnlineUsersCallback(OnlineUsersCallback callback) {
        this.onlineUsersCallback = callback;
    }
    
    public void setHistoryCallback(HistoryCallback callback) {
        this.historyCallback = callback;
    }
    
    public void setSessionCallback(SessionCallback callback) {
        this.sessionCallback = callback;
    }

    // ==================== SEND METHODS ====================
    
    public void sendMessage(String msg) {
        if (out != null) {
            out.println(msg);
            System.out.println("📤 Sent: " + msg);
        }
    }
    
    public void sendLogin(String username, String password) {
        this.username = username;
        sendMessage("LOGIN:" + username + ":" + password);
    }
    
    public void sendRegister(String username, String password) {
        sendMessage("REGISTER:" + username + ":" + password);
    }
    
    public void sendLogout() {
        sendMessage("LOGOUT");
    }
    
    public void sendGetOnlineUsers() {
        sendMessage("GET_ONLINE_USERS");
    }
    
    public void sendLeaderboardRequest(int limit) {
        sendMessage("GET_LEADERBOARD:" + limit);
    }
    
    public void sendCreateRoom() {
        sendMessage("CREATE_ROOM");
    }
    
    public void sendJoinRoom(String roomCode) {
        sendMessage("JOIN_ROOM:" + roomCode);
    }
    
    public void sendLeaveRoom() {
        sendMessage("LEAVE_ROOM");
    }
    
    public void sendReady() {
        sendMessage("READY");
    }
    
    public void sendUnready() {
        sendMessage("UNREADY");
    }
    
    public void sendInvitePlayer(int toUserId) {
        sendMessage("INVITE_PLAYER:" + toUserId);
    }
    
    public void sendRespondInvitation(int invitationId, boolean accept) {
        sendMessage("RESPOND_INVITATION:" + invitationId + ":" + accept);
    }
    
    public void sendGetPendingInvitations() {
        sendMessage("GET_PENDING_INVITATIONS");
    }
    
    public void sendChat(String message) {
        sendMessage("CHAT:" + message);
    }
    
    public void sendStartSession(String gameType) {
        sendMessage("START_SESSION:" + gameType);
    }
    
    public void sendSaveScore(int score) {
        sendMessage("SAVE_SCORE:" + score);
    }
    
    public void sendGetHistory(String gameType, int limit) {
        sendMessage("GET_HISTORY:" + gameType + ":" + limit);
    }
    
    public void sendGetSessionDetails(int sessionId) {
        sendMessage("GET_SESSION_DETAILS:" + sessionId);
    }

    // ==================== MESSAGE HANDLER ====================
    
    private void handleMessage(String msg) {
        System.out.println("📥 Received: " + msg);
        
        if (msg.startsWith("LOGIN_SUCCESS")) {
            handleLoginSuccess(msg);
        } else if (msg.startsWith("LOGIN_FAIL")) {
            handleLoginFail(msg);
        } else if (msg.startsWith("REGISTER_SUCCESS")) {
            handleRegisterSuccess(msg);
        } else if (msg.startsWith("REGISTER_FAIL")) {
            handleRegisterFail(msg);
        } else if (msg.startsWith("LEADERBOARD:")) {
            handleLeaderboard(msg);
        } else if (msg.startsWith("ONLINE_USERS:")) {
            handleOnlineUsers(msg);
        } else if (msg.startsWith("ROOM_CREATED:")) {
            handleRoomCreated(msg);
        } else if (msg.startsWith("ROOM_CREATE_FAIL")) {
            handleRoomCreateFail(msg);
        } else if (msg.startsWith("JOIN_ROOM_SUCCESS:")) {
            handleJoinRoomSuccess(msg);
        } else if (msg.startsWith("JOIN_ROOM_FAIL")) {
            handleJoinRoomFail(msg);
        } else if (msg.startsWith("LEAVE_ROOM_SUCCESS")) {
            handleLeaveRoomSuccess();
        } else if (msg.startsWith("ROOM_CLOSED")) {
            handleRoomClosed();
        } else if (msg.startsWith("ROOM_MEMBERS:")) {
            handleRoomMembers(msg);
        } else if (msg.startsWith("ROOM_INVITATION:")) {
            handleInvitation(msg);
        } else if (msg.startsWith("INVITATION_ACCEPTED:")) {
            handleInvitationAccepted(msg);
        } else if (msg.startsWith("INVITATION_REJECTED")) {
            handleInvitationRejected();
        } else if (msg.startsWith("CHAT:")) {
            handleChat(msg);
        } else if (msg.startsWith("START_GAME:")) {
            handleStartGame(msg);
        } else if (msg.startsWith("SESSION_CREATED:")) {
            handleSessionCreated(msg);
        } else if (msg.startsWith("SAVE_SCORE_SUCCESS")) {
            handleSaveScoreSuccess();
        } else if (msg.startsWith("HISTORY:")) {
            handleHistory(msg);
        } else if (msg.startsWith("SESSION_DETAILS:")) {
            handleSessionDetails(msg);
        } else if (msg.startsWith("ERROR:")) {
            handleError(msg);
        }
    }

    // ==================== HANDLE SPECIFIC MESSAGES ====================
    
    private void handleLoginSuccess(String msg) {
        String[] parts = msg.split(":");
        if (parts.length >= 3) {
            userId = Integer.parseInt(parts[1]);
            username = parts[2];
            
            SwingUtilities.invokeLater(() -> {
                if (loginCallback != null) {
                    loginCallback.onLoginSuccess(userId, username);
                }
            });
        }
    }
    
    private void handleLoginFail(String msg) {
        String error = msg.substring("LOGIN_FAIL:".length());
        SwingUtilities.invokeLater(() -> {
            if (loginCallback != null) {
                loginCallback.onLoginFail(error);
            }
        });
    }
    
    private void handleRegisterSuccess(String msg) {
        String regUsername = msg.split(":")[1];
        SwingUtilities.invokeLater(() -> {
            if (registerCallback != null) {
                registerCallback.onRegisterSuccess(regUsername);
            }
        });
    }
    
    private void handleRegisterFail(String msg) {
        String error = msg.substring("REGISTER_FAIL:".length());
        SwingUtilities.invokeLater(() -> {
            if (registerCallback != null) {
                registerCallback.onRegisterFail(error);
            }
        });
    }
    
    private void handleLeaderboard(String msg) {
        String data = msg.substring("LEADERBOARD:".length());
        List<String[]> leaderboard = new ArrayList<>();
        
        if (!data.trim().isEmpty()) {
            String[] rows = data.split(";");
            for (String row : rows) {
                String[] userScore = row.split(":");
                if (userScore.length == 2) {
                    leaderboard.add(new String[]{userScore[0], userScore[1]});
                }
            }
        }
        
        SwingUtilities.invokeLater(() -> {
            if (leaderboardCallback != null) {
                leaderboardCallback.onLeaderboardReceived(leaderboard);
            }
        });
    }
    
    private void handleOnlineUsers(String msg) {
        String data = msg.substring("ONLINE_USERS:".length());
        List<OnlineUser> users = new ArrayList<>();
        
        if (!data.trim().isEmpty()) {
            String[] userStrings = data.split(";");
            for (String userStr : userStrings) {
                String[] parts = userStr.split(",");
                if (parts.length >= 3) {
                    int id = Integer.parseInt(parts[0]);
                    String name = parts[1];
                    Integer roomId = "null".equals(parts[2]) ? null : Integer.parseInt(parts[2]);
                    users.add(new OnlineUser(id, name, roomId));
                }
            }
        }
        
        SwingUtilities.invokeLater(() -> {
            if (onlineUsersCallback != null) {
                onlineUsersCallback.onOnlineUsersReceived(users);
            }
        });
    }
    
    private void handleRoomCreated(String msg) {
        String[] parts = msg.split(":");
        if (parts.length >= 3) {
            int roomId = Integer.parseInt(parts[1]);
            String roomCode = parts[2];
            
            SwingUtilities.invokeLater(() -> {
                if (roomCallback != null) {
                    roomCallback.onRoomCreated(roomId, roomCode);
                }
            });
        }
    }
    
    private void handleRoomCreateFail(String msg) {
        String error = msg.substring("ROOM_CREATE_FAIL:".length());
        SwingUtilities.invokeLater(() -> {
            if (roomCallback != null) {
                roomCallback.onRoomFail(error);
            }
        });
    }
    
    private void handleJoinRoomSuccess(String msg) {
        String[] parts = msg.split(":");
        if (parts.length >= 3) {
            int roomId = Integer.parseInt(parts[1]);
            String roomCode = parts[2];
            
            SwingUtilities.invokeLater(() -> {
                if (roomCallback != null) {
                    roomCallback.onRoomJoined(roomId, roomCode);
                }
            });
        }
    }
    
    private void handleJoinRoomFail(String msg) {
        String error = msg.substring("JOIN_ROOM_FAIL:".length());
        SwingUtilities.invokeLater(() -> {
            if (roomCallback != null) {
                roomCallback.onRoomFail(error);
            }
        });
    }
    
    private void handleLeaveRoomSuccess() {
        SwingUtilities.invokeLater(() -> {
            if (roomCallback != null) {
                roomCallback.onRoomLeft();
            }
        });
    }
    
    private void handleRoomClosed() {
        SwingUtilities.invokeLater(() -> {
            if (roomCallback != null) {
                roomCallback.onRoomClosed();
            }
        });
    }
    
    private void handleRoomMembers(String msg) {
        String data = msg.substring("ROOM_MEMBERS:".length());
        List<RoomMember> members = new ArrayList<>();
        
        if (!data.trim().isEmpty()) {
            String[] memberStrings = data.split(";");
            for (String memberStr : memberStrings) {
                String[] parts = memberStr.split(",");
                if (parts.length >= 3) {
                    String name = parts[0];
                    boolean isHost = Boolean.parseBoolean(parts[1]);
                    boolean isReady = Boolean.parseBoolean(parts[2]);
                    members.add(new RoomMember(name, isHost, isReady));
                }
            }
        }
        
        SwingUtilities.invokeLater(() -> {
            if (roomCallback != null) {
                roomCallback.onRoomMembersUpdate(members);
            }
        });
    }
    
    private void handleInvitation(String msg) {
        String[] parts = msg.split(":");
        if (parts.length >= 5) {
            int invitationId = Integer.parseInt(parts[1]);
            String roomCode = parts[2];
            String fromUsername = parts[3];
            int roomId = Integer.parseInt(parts[4]);
            
            SwingUtilities.invokeLater(() -> {
                if (invitationCallback != null) {
                    invitationCallback.onInvitationReceived(invitationId, roomCode, fromUsername, roomId);
                }
            });
        }
    }
    
    private void handleInvitationAccepted(String msg) {
        String[] parts = msg.split(":");
        if (parts.length >= 3) {
            int roomId = Integer.parseInt(parts[1]);
            String roomCode = parts[2];
            
            SwingUtilities.invokeLater(() -> {
                if (roomCallback != null) {
                    roomCallback.onRoomJoined(roomId, roomCode);
                }
            });
        }
    }
    
    private void handleInvitationRejected() {
        SwingUtilities.invokeLater(() -> {
            if (invitationCallback != null) {
                invitationCallback.onInvitationRejected();
            }
        });
    }
    
    private void handleChat(String msg) {
        String data = msg.substring("CHAT:".length());
        String[] parts = data.split(":", 2);
        
        if (parts.length >= 2) {
            String sender = parts[0];
            String message = parts[1];
            
            SwingUtilities.invokeLater(() -> {
                if (chatCallback != null) {
                    chatCallback.onChatReceived(sender, message);
                }
            });
        }
    }
    
    private void handleStartGame(String msg) {
        String[] parts = msg.split(":");
        if (parts.length >= 2) {
            int sessionId = Integer.parseInt(parts[1]);
            
            SwingUtilities.invokeLater(() -> {
                if (roomCallback != null) {
                    roomCallback.onGameStart(sessionId);
                }
            });
        }
    }
    
    private void handleSessionCreated(String msg) {
        String[] parts = msg.split(":");
        if (parts.length >= 2) {
            int sessionId = Integer.parseInt(parts[1]);
            
            SwingUtilities.invokeLater(() -> {
                if (sessionCallback != null) {
                    sessionCallback.onSessionCreated(sessionId);
                }
            });
        }
    }
    
    private void handleSaveScoreSuccess() {
        SwingUtilities.invokeLater(() -> {
            if (sessionCallback != null) {
                sessionCallback.onScoreSaved();
            }
        });
    }
    
    private void handleHistory(String msg) {
        String[] parts = msg.split(":", 3);
        if (parts.length < 3) return;
        
        String gameType = parts[1];
        String data = parts[2];
        
        List<HistoryRecord> history = new ArrayList<>();
        
        if (!data.trim().isEmpty()) {
            String[] records = data.split(";");
            for (String record : records) {
                String[] fields = record.split(",");
                if (fields.length >= 4) {
                    int sessionId = Integer.parseInt(fields[0]);
                    String timestamp = fields[1];
                    int score = Integer.parseInt(fields[2]);
                    String roomCode = "null".equals(fields[3]) ? null : fields[3];
                    
                    history.add(new HistoryRecord(sessionId, gameType, timestamp, score, roomCode));
                }
            }
        }
        
        SwingUtilities.invokeLater(() -> {
            if (historyCallback != null) {
                historyCallback.onHistoryReceived(gameType, history);
            }
        });
    }
    
    private void handleSessionDetails(String msg) {
        String data = msg.substring("SESSION_DETAILS:".length());
        List<SessionPlayer> players = new ArrayList<>();
        
        if (!data.trim().isEmpty()) {
            String[] playerStrings = data.split(";");
            for (String playerStr : playerStrings) {
                String[] parts = playerStr.split(",");
                if (parts.length >= 2) {
                    String name = parts[0];
                    int score = Integer.parseInt(parts[1]);
                    players.add(new SessionPlayer(name, score));
                }
            }
        }
        
        SwingUtilities.invokeLater(() -> {
            if (historyCallback != null) {
                historyCallback.onSessionDetailsReceived(players);
            }
        });
    }
    
    private void handleError(String msg) {
        System.err.println("❌ Server error: " + msg);
    }

    // ==================== CALLBACK INTERFACES ====================
    
    public interface LoginCallback {
        void onLoginSuccess(int userId, String username);
        void onLoginFail(String error);
    }

    public interface RegisterCallback {
        void onRegisterSuccess(String username);
        void onRegisterFail(String error);
    }

    public interface LeaderboardCallback {
        void onLeaderboardReceived(List<String[]> leaderboard);
    }
    
    public interface RoomCallback {
        void onRoomCreated(int roomId, String roomCode);
        void onRoomJoined(int roomId, String roomCode);
        void onRoomLeft();
        void onRoomClosed();
        void onRoomFail(String error);
        void onRoomMembersUpdate(List<RoomMember> members);
        void onGameStart(int sessionId);
    }
    
    public interface InvitationCallback {
        void onInvitationReceived(int invitationId, String roomCode, String fromUsername, int roomId);
        void onInvitationRejected();
    }
    
    public interface ChatCallback {
        void onChatReceived(String sender, String message);
    }
    
    public interface OnlineUsersCallback {
        void onOnlineUsersReceived(List<OnlineUser> users);
    }
    
    public interface HistoryCallback {
        void onHistoryReceived(String gameType, List<HistoryRecord> history);
        void onSessionDetailsReceived(List<SessionPlayer> players);
    }
    
    public interface SessionCallback {
        void onSessionCreated(int sessionId);
        void onScoreSaved();
    }

    // ==================== DATA CLASSES ====================
    
    public static class OnlineUser {
        public final int id;
        public final String username;
        public final Integer currentRoomId;
        
        public OnlineUser(int id, String username, Integer currentRoomId) {
            this.id = id;
            this.username = username;
            this.currentRoomId = currentRoomId;
        }
    }
    
    public static class RoomMember {
        public final String username;
        public final boolean isHost;
        public final boolean isReady;
        
        public RoomMember(String username, boolean isHost, boolean isReady) {
            this.username = username;
            this.isHost = isHost;
            this.isReady = isReady;
        }
    }
    
    public static class HistoryRecord {
        public final int sessionId;
        public final String gameType;
        public final String timestamp;
        public final int score;
        public final String roomCode;
        
        public HistoryRecord(int sessionId, String gameType, String timestamp, int score, String roomCode) {
            this.sessionId = sessionId;
            this.gameType = gameType;
            this.timestamp = timestamp;
            this.score = score;
            this.roomCode = roomCode;
        }
    }
    
    public static class SessionPlayer {
        public final String username;
        public final int score;
        
        public SessionPlayer(String username, int score) {
            this.username = username;
            this.score = score;
        }
    }
    
    // ==================== GETTERS ====================
    
    public int getUserId() {
        return userId;
    }
    
    public String getUsername() {
        return username;
    }
    
    public void close() {
        try {
            sendLogout();
            if (socket != null) socket.close();
        } catch (IOException e) {
            System.err.println("❌ Close error: " + e.getMessage());
        }
    }
}
