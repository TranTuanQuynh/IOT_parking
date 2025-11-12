package trashgame;

import javax.swing.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.util.List;
import java.util.Timer;
import java.util.TimerTask;

public class RoomOptionsPanel extends JPanel {
    private MainFrame parent;
    private Client client;
    private int userId;
    private String username;
    
    private Integer currentRoomId;
    private String currentRoomCode;
    private boolean isInRoom = false;
    
    // UI Components
    private JPanel onlineUsersPanel;
    private JPanel roomPanel;
    private JPanel chatPanel;
    
    private DefaultListModel<String> onlineListModel;
    private JList<String> onlineList;
    
    private DefaultTableModel roomMembersModel;
    private JTable roomMembersTable;
    
    private JTextArea chatArea;
    private JTextField chatInput;
    
    private JButton createRoomBtn;
    private JButton joinRoomBtn;
    private JButton leaveRoomBtn;
    private JButton readyBtn;
    private JButton backBtn;
    
    private JLabel roomCodeLabel;
    private JLabel statusLabel;
    
    private java.util.List<Client.OnlineUser> cachedOnlineUsers;
    
    private Timer refreshTimer;

    public RoomOptionsPanel(MainFrame parent, Client client, int userId, String username) {
        this.parent = parent;
        this.client = client;
        this.userId = userId;
        this.username = username;
        
        setLayout(new BorderLayout(10, 10));
        setBackground(new Color(30, 30, 30));
        setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));
        
        initUI();
        setupCallbacks();
        
        // Request initial data
        client.sendGetOnlineUsers();
        
        // Auto-refresh online users every 5 seconds
        refreshTimer = new Timer();
        refreshTimer.scheduleAtFixedRate(new TimerTask() {
            @Override
            public void run() {
                if (client != null) {
                    client.sendGetOnlineUsers();
                }
            }
        }, 5000, 5000);
    }
    
    private void initUI() {
        // Top panel: Title + Back button
        JPanel topPanel = createTopPanel();
        add(topPanel, BorderLayout.NORTH);
        
        // Center: Split between Online Users (left) and Room (right)
        JSplitPane centerSplitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
        centerSplitPane.setDividerLocation(250);
        centerSplitPane.setOpaque(false);
        
        // Left: Online users list
        onlineUsersPanel = createOnlineUsersPanel();
        centerSplitPane.setLeftComponent(onlineUsersPanel);
        
        // Right: Room panel (members + chat)
        JPanel rightPanel = new JPanel(new BorderLayout(5, 5));
        rightPanel.setOpaque(false);
        
        roomPanel = createRoomPanel();
        chatPanel = createChatPanel();
        
        JSplitPane roomSplitPane = new JSplitPane(JSplitPane.VERTICAL_SPLIT);
        roomSplitPane.setDividerLocation(200);
        roomSplitPane.setTopComponent(roomPanel);
        roomSplitPane.setBottomComponent(chatPanel);
        roomSplitPane.setOpaque(false);
        
        rightPanel.add(roomSplitPane, BorderLayout.CENTER);
        
        centerSplitPane.setRightComponent(rightPanel);
        add(centerSplitPane, BorderLayout.CENTER);
        
        // Bottom: Action buttons
        JPanel bottomPanel = createBottomPanel();
        add(bottomPanel, BorderLayout.SOUTH);
        
        updateUIState();
    }
    
    private JPanel createTopPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setOpaque(false);
        
        backBtn = new JButton("← Back");
        backBtn.setFont(new Font("Segoe UI", Font.BOLD, 14));
        //backBtn.setForeground(Color.WHITE);
        backBtn.setBackground(new Color(80, 80, 80));
        backBtn.setFocusPainted(false);
        backBtn.addActionListener(e -> parent.showModeSelection());
        
        JLabel titleLabel = new JLabel("🏠 Multiplayer Lobby", SwingConstants.CENTER);
        titleLabel.setFont(new Font("Segoe UI Emoji", Font.BOLD, 24));
        titleLabel.setForeground(new Color(0, 255, 153));
        
        statusLabel = new JLabel("Not in room", SwingConstants.RIGHT);
        statusLabel.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        statusLabel.setForeground(new Color(200, 200, 200));
        
        panel.add(backBtn, BorderLayout.WEST);
        panel.add(titleLabel, BorderLayout.CENTER);
        panel.add(statusLabel, BorderLayout.EAST);
        
        return panel;
    }
    
    private JPanel createOnlineUsersPanel() {
        JPanel panel = new JPanel(new BorderLayout(5, 5));
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createTitledBorder(
            BorderFactory.createLineBorder(new Color(0, 200, 100), 2),
            "👥 Online Players",
            0, 0,
            new Font("Segoe UI Emoji", Font.BOLD, 14),
            Color.WHITE
        ));
        
        onlineListModel = new DefaultListModel<>();
        onlineList = new JList<>(onlineListModel);
        onlineList.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        onlineList.setBackground(new Color(50, 50, 50));
        onlineList.setForeground(Color.WHITE);
        onlineList.setSelectionBackground(new Color(0, 150, 200));
        
        // Double-click to invite
        onlineList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && isInRoom) {
                    int index = onlineList.locationToIndex(e.getPoint());
                    if (index >= 0 && cachedOnlineUsers != null && index < cachedOnlineUsers.size()) {
                        Client.OnlineUser user = cachedOnlineUsers.get(index);
                        if (user.currentRoomId == null) {
                            int confirm = JOptionPane.showConfirmDialog(
                                RoomOptionsPanel.this,
                                "Invite " + user.username + " to your room?",
                                "Send Invitation",
                                JOptionPane.YES_NO_OPTION
                            );
                            if (confirm == JOptionPane.YES_OPTION) {
                                client.sendInvitePlayer(user.id);
                                JOptionPane.showMessageDialog(RoomOptionsPanel.this, 
                                    "Invitation sent to " + user.username);
                            }
                        } else {
                            JOptionPane.showMessageDialog(RoomOptionsPanel.this, 
                                user.username + " is already in a room");
                        }
                    }
                }
            }
        });
        
        JScrollPane scrollPane = new JScrollPane(onlineList);
        scrollPane.setOpaque(false);
        scrollPane.getViewport().setOpaque(false);
        
        panel.add(scrollPane, BorderLayout.CENTER);
        
        return panel;
    }
    
    private JPanel createRoomPanel() {
        JPanel panel = new JPanel(new BorderLayout(5, 5));
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createTitledBorder(
            BorderFactory.createLineBorder(new Color(255, 165, 0), 2),
            "🎮 Room Members",
            0, 0,
            new Font("Segoe UI Emoji", Font.BOLD, 14),
            Color.WHITE
        ));
        
        roomCodeLabel = new JLabel("Room: Not joined", SwingConstants.CENTER);
        roomCodeLabel.setFont(new Font("Segoe UI", Font.BOLD, 16));
        roomCodeLabel.setForeground(Color.YELLOW);
        roomCodeLabel.setBorder(BorderFactory.createEmptyBorder(5, 0, 5, 0));
        
        roomMembersModel = new DefaultTableModel(
            new Object[]{"Player", "Status"}, 0
        ) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        
        roomMembersTable = new JTable(roomMembersModel);
        roomMembersTable.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        roomMembersTable.setRowHeight(30);
        roomMembersTable.setBackground(new Color(50, 50, 50));
        roomMembersTable.setForeground(Color.WHITE);
        roomMembersTable.setSelectionBackground(new Color(100, 100, 150));
        roomMembersTable.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 14));
        roomMembersTable.getTableHeader().setBackground(new Color(40, 40, 40));
        roomMembersTable.getTableHeader().setForeground(Color.YELLOW);
        
        JScrollPane scrollPane = new JScrollPane(roomMembersTable);
        scrollPane.setOpaque(false);
        scrollPane.getViewport().setOpaque(false);
        
        panel.add(roomCodeLabel, BorderLayout.NORTH);
        panel.add(scrollPane, BorderLayout.CENTER);
        
        return panel;
    }
    
    private JPanel createChatPanel() {
        JPanel panel = new JPanel(new BorderLayout(5, 5));
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createTitledBorder(
            BorderFactory.createLineBorder(new Color(100, 150, 255), 2),
            "💬 Room Chat",
            0, 0,
            new Font("Segoe UI Emoji", Font.BOLD, 14),
            Color.WHITE
        ));
        
        chatArea = new JTextArea();
        chatArea.setEditable(false);
        chatArea.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        chatArea.setBackground(new Color(40, 40, 40));
        chatArea.setForeground(Color.WHITE);
        chatArea.setLineWrap(true);
        chatArea.setWrapStyleWord(true);
        
        JScrollPane chatScrollPane = new JScrollPane(chatArea);
        chatScrollPane.setOpaque(false);
        chatScrollPane.getViewport().setOpaque(false);
        
        chatInput = new JTextField();
        chatInput.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        chatInput.setBackground(new Color(60, 60, 60));
        chatInput.setForeground(Color.WHITE);
        chatInput.setCaretColor(Color.WHITE);
        chatInput.setEnabled(false);
        
        chatInput.addActionListener(e -> {
            String message = chatInput.getText().trim();
            if (!message.isEmpty() && isInRoom) {
                client.sendChat(message);
                chatInput.setText("");
            }
        });
        
        panel.add(chatScrollPane, BorderLayout.CENTER);
        panel.add(chatInput, BorderLayout.SOUTH);
        
        return panel;
    }
    
    private JPanel createBottomPanel() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.CENTER, 15, 10));
        panel.setOpaque(false);
        
        createRoomBtn = createStyledButton("🏠 Create Room", new Color(0, 150, 255));
        createRoomBtn.addActionListener(e -> {
            client.sendCreateRoom();
        });
        
        joinRoomBtn = createStyledButton("🚪 Join Room", new Color(0, 200, 100));
        joinRoomBtn.addActionListener(e -> {
            String roomCode = JOptionPane.showInputDialog(
                this,
                "Enter room code:",
                "Join Room",
                JOptionPane.QUESTION_MESSAGE
            );
            
            if (roomCode != null && !roomCode.trim().isEmpty()) {
                client.sendJoinRoom(roomCode.trim());
            }
        });
        
        leaveRoomBtn = createStyledButton("🚪 Leave Room", new Color(200, 50, 50));
        leaveRoomBtn.addActionListener(e -> {
            int confirm = JOptionPane.showConfirmDialog(
                this,
                "Leave room?",
                "Confirm",
                JOptionPane.YES_NO_OPTION
            );
            if (confirm == JOptionPane.YES_OPTION) {
                client.sendLeaveRoom();
            }
        });
        leaveRoomBtn.setEnabled(false);
        
        readyBtn = createStyledButton("✓ Ready", new Color(255, 165, 0));
        readyBtn.addActionListener(e -> {
            if (readyBtn.getText().contains("Ready")) {
                client.sendReady();
            } else {
                client.sendUnready();
            }
        });
        readyBtn.setEnabled(false);
        
        panel.add(createRoomBtn);
        panel.add(joinRoomBtn);
        panel.add(leaveRoomBtn);
        panel.add(readyBtn);
        
        return panel;
    }
    
    private JButton createStyledButton(String text, Color color) {
        JButton btn = new JButton(text);
        btn.setFont(new Font("Segoe UI Emoji", Font.BOLD, 14));
        //;
        btn.setBackground(new Color(60, 60, 60));
        btn.setFocusPainted(false);
        btn.setBorderPainted(false);
        btn.setPreferredSize(new Dimension(150, 40));
        btn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        
        btn.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(color, 2),
            BorderFactory.createEmptyBorder(5, 10, 5, 10)
        ));
        
        btn.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                if (btn.isEnabled()) {
                    btn.setBackground(color);
                }
            }
            
            @Override
            public void mouseExited(MouseEvent e) {
                btn.setBackground(new Color(60, 60, 60));
            }
        });
        
        return btn;
    }
    
    private void setupCallbacks() {
        // Room callbacks
        client.setRoomCallback(new Client.RoomCallback() {
            @Override
            public void onRoomCreated(int roomId, String roomCode) {
                currentRoomId = roomId;
                currentRoomCode = roomCode;
                isInRoom = true;
                roomCodeLabel.setText("Room: " + roomCode);
                statusLabel.setText("In room: " + roomCode);
                updateUIState();
                JOptionPane.showMessageDialog(RoomOptionsPanel.this, 
                    "Room created: " + roomCode);
            }
            
            @Override
            public void onRoomJoined(int roomId, String roomCode) {
                currentRoomId = roomId;
                currentRoomCode = roomCode;
                isInRoom = true;
                roomCodeLabel.setText("Room: " + roomCode);
                statusLabel.setText("In room: " + roomCode);
                updateUIState();
                JOptionPane.showMessageDialog(RoomOptionsPanel.this, 
                    "Joined room: " + roomCode);
            }
            
            @Override
            public void onRoomLeft() {
                currentRoomId = null;
                currentRoomCode = null;
                isInRoom = false;
                roomCodeLabel.setText("Room: Not joined");
                statusLabel.setText("Not in room");
                roomMembersModel.setRowCount(0);
                chatArea.setText("");
                updateUIState();
            }
            
            @Override
            public void onRoomClosed() {
                JOptionPane.showMessageDialog(RoomOptionsPanel.this, 
                    "Room closed by host", "Room Closed", JOptionPane.WARNING_MESSAGE);
                onRoomLeft();
            }
            
            @Override
            public void onRoomFail(String error) {
                JOptionPane.showMessageDialog(RoomOptionsPanel.this, 
                    "Room error: " + error, "Error", JOptionPane.ERROR_MESSAGE);
            }
            
            @Override
            public void onRoomMembersUpdate(List<Client.RoomMember> members) {
                roomMembersModel.setRowCount(0);
                for (Client.RoomMember m : members) {
                    String status = "";
                    if (m.isHost) status += "👑 Host ";
                    if (m.isReady) status += "✓ Ready";
                    else if (!m.isHost) status += "⏳ Waiting";
                    
                    roomMembersModel.addRow(new Object[]{m.username, status});
                }
            }
            
            @Override
            public void onGameStart(int sessionId) {
                JOptionPane.showMessageDialog(RoomOptionsPanel.this, 
                    "Game starting!", "Start", JOptionPane.INFORMATION_MESSAGE);
                parent.startMultiplayerGame(sessionId);
            }
        });
        
        // Chat callback
        client.setChatCallback((sender, message) -> {
            chatArea.append(sender + ": " + message + "\n");
            chatArea.setCaretPosition(chatArea.getDocument().getLength());
        });
        
        // Online users callback
        client.setOnlineUsersCallback(users -> {
            cachedOnlineUsers = users;
            onlineListModel.clear();
            for (Client.OnlineUser user : users) {
                String status = user.currentRoomId != null ? " 🎮" : " 🟢";
                onlineListModel.addElement(user.username + status);
            }
        });
        
        // Invitation callback
        client.setInvitationCallback(new Client.InvitationCallback() {
            @Override
            public void onInvitationReceived(int invitationId, String roomCode, String fromUsername, int roomId) {
                int response = JOptionPane.showConfirmDialog(
                    RoomOptionsPanel.this,
                    fromUsername + " invites you to room " + roomCode + "\nAccept?",
                    "Room Invitation",
                    JOptionPane.YES_NO_OPTION
                );
                
                client.sendRespondInvitation(invitationId, response == JOptionPane.YES_OPTION);
            }
            
            @Override
            public void onInvitationRejected() {
                // Do nothing
            }
        });
    }
    
    private void updateUIState() {
        createRoomBtn.setEnabled(!isInRoom);
        joinRoomBtn.setEnabled(!isInRoom);
        leaveRoomBtn.setEnabled(isInRoom);
        readyBtn.setEnabled(isInRoom);
        chatInput.setEnabled(isInRoom);
    }
    
    public void cleanup() {
        if (refreshTimer != null) {
            refreshTimer.cancel();
        }
    }
}

