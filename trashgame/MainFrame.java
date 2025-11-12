
package trashgame;

import java.awt.*;
import javax.swing.*;

public class MainFrame extends JFrame {
    private CardLayout cardLayout;
    private JPanel cards;

    private LoginPanel loginPanel;
    private ModeSelectionPanel modePanel;
    private RoomOptionsPanel roomPanel;
    private HistoryPanel historyPanel;
    private GamePanel gamePanel;
    private ControlPanel controlPanel;

    public static final String CARD_LOGIN = "Login";
    public static final String CARD_MODE = "Mode";
    public static final String CARD_ROOM = "Room";
    public static final String CARD_HISTORY = "History";
    public static final String CARD_GAME = "Game";
    public static final String CARD_CONTROL = "Control";

    private int currentUserId;
    private String currentUsername;
    private Client client;
    private Integer currentSessionId;

    public MainFrame() {
        setTitle("🗑️ Trash Sorting Game");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1000, 700);
        setLocationRelativeTo(null);

        cardLayout = new CardLayout();
        cards = new JPanel(cardLayout);

        // Connect to server
        try {
            client = new Client("localhost", 12345);
            System.out.println("✅ Connected to server");
        } catch (Exception e) {
            System.err.println("❌ Cannot connect to server");
            e.printStackTrace();
            JOptionPane.showMessageDialog(this, 
                "Cannot connect to server!\nPlease make sure the server is running.",
                "Connection Error",
                JOptionPane.ERROR_MESSAGE);
        }

        // Initialize panels
        loginPanel = new LoginPanel(this, client);
        modePanel = new ModeSelectionPanel(this);
        controlPanel = new ControlPanel(this);

        cards.add(loginPanel, CARD_LOGIN);
        cards.add(modePanel, CARD_MODE);
        cards.add(controlPanel, CARD_CONTROL);

        add(cards);
        setVisible(true);

        cardLayout.show(cards, CARD_LOGIN);
    }

    // ==================== USER MANAGEMENT ====================
    
    public void setCurrentUser(int userId) {
        this.currentUserId = userId;
    }

    public int getCurrentUser() {
        return currentUserId;
    }

    public void setCurrentUsername(String username) {
        this.currentUsername = username;
    }

    public String getCurrentUsername() {
        return currentUsername;
    }

    public Client getClient() {
        return client;
    }
    
    public void setCurrentSessionId(Integer sessionId) {
        this.currentSessionId = sessionId;
    }
    
    public Integer getCurrentSessionId() {
        return currentSessionId;
    }

    // ==================== NAVIGATION ====================
    
    public void showModeSelection() {
        // Cleanup previous panels
        if (roomPanel != null) {
            roomPanel.cleanup();
        }
        
        // Reload mode panel to refresh leaderboard
        cards.remove(modePanel);
        modePanel = new ModeSelectionPanel(this);
        cards.add(modePanel, CARD_MODE);
        
        cardLayout.show(cards, CARD_MODE);
    }

    public void showRoomOptions() {
        if (client == null || currentUserId == 0 || currentUsername == null) {
            JOptionPane.showMessageDialog(this,
                "Please login first!",
                "Not Logged In",
                JOptionPane.WARNING_MESSAGE);
            cardLayout.show(cards, CARD_LOGIN);
            return;
        }

        // Cleanup and recreate room panel
        if (roomPanel != null) {
            roomPanel.cleanup();
            cards.remove(roomPanel);
        }

        roomPanel = new RoomOptionsPanel(this, client, currentUserId, currentUsername);
        cards.add(roomPanel, CARD_ROOM);
        
        cardLayout.show(cards, CARD_ROOM);
        roomPanel.requestFocusInWindow();
    }
    
    public void showHistory() {
        if (client == null || currentUserId == 0) {
            JOptionPane.showMessageDialog(this,
                "Please login first!",
                "Not Logged In",
                JOptionPane.WARNING_MESSAGE);
            cardLayout.show(cards, CARD_LOGIN);
            return;
        }

        // Cleanup and recreate history panel
        if (historyPanel != null) {
            cards.remove(historyPanel);
        }

        historyPanel = new HistoryPanel(this, client, currentUserId);
        cards.add(historyPanel, CARD_HISTORY);
        
        cardLayout.show(cards, CARD_HISTORY);
    }

    // ==================== GAME MANAGEMENT ====================
    
    public void startSinglePlayer() {
        // Cleanup previous game
        if (gamePanel != null) {
            gamePanel.cleanup();
            cards.remove(gamePanel);
        }

        // Create session
        if (client != null) {
            client.setSessionCallback(new Client.SessionCallback() {
                @Override
                public void onSessionCreated(int sessionId) {
                    setCurrentSessionId(sessionId);
                    System.out.println("🎮 Single-player session created: " + sessionId);
                }
                
                @Override
                public void onScoreSaved() {
                    System.out.println("💾 Score saved successfully");
                }
            });
            
            client.sendStartSession("single");
        }

        // Start game
        gamePanel = new GamePanel(this, null);
        cards.add(gamePanel, CARD_GAME);
        cardLayout.show(cards, CARD_GAME);
        gamePanel.requestFocusInWindow();
    }

    public void startMultiplayerGame(Integer sessionId) {
        // Cleanup previous game
        if (gamePanel != null) {
            gamePanel.cleanup();
            cards.remove(gamePanel);
        }

        setCurrentSessionId(sessionId);
        
        // Start game
        gamePanel = new GamePanel(this, sessionId);
        cards.add(gamePanel, CARD_GAME);
        cardLayout.show(cards, CARD_GAME);
        gamePanel.requestFocusInWindow();
    }

    public void showControlPanel(int finalScore) {
        System.out.println("🎯 Game finished with score: " + finalScore);
        
        // Save score
        if (client != null && currentSessionId != null) {
            client.sendSaveScore(finalScore);
        }
        
        controlPanel.setScore(finalScore);
        cardLayout.show(cards, CARD_CONTROL);
    }

    // ==================== MAIN ====================
    
    public static void main(String[] args) {
        // Set look and feel
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception e) {
            e.printStackTrace();
        }
        
        SwingUtilities.invokeLater(() -> new MainFrame());
    }
    
    @Override
    public void dispose() {
        // Cleanup
        if (roomPanel != null) {
            roomPanel.cleanup();
        }
        if (client != null) {
            client.close();
        }
        super.dispose();
    }
}

