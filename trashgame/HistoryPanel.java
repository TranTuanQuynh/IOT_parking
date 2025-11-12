package trashgame;

import javax.swing.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.text.SimpleDateFormat;
import java.util.List;

public class HistoryPanel extends JPanel {
    private MainFrame parent;
    private Client client;
    private int userId;
    
    private JTabbedPane tabbedPane;
    
    // Single-player tab
    private DefaultTableModel singleTableModel;
    private JTable singleTable;
    
    // Multiplayer tab
    private DefaultTableModel multiTableModel;
    private JTable multiTable;
    
    private JComboBox<String> limitComboBox;
    private JButton refreshBtn;
    private JButton backBtn;
    
    private SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");

    public HistoryPanel(MainFrame parent, Client client, int userId) {
        this.parent = parent;
        this.client = client;
        this.userId = userId;
        
        setLayout(new BorderLayout(10, 10));
        setBackground(new Color(30, 30, 30));
        setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        
        initUI();
        setupCallbacks();
        
        // Load initial data
        loadHistory("single", 50);
        loadHistory("multiplayer", 50);
    }
    
    private void initUI() {
        // Top panel
        JPanel topPanel = createTopPanel();
        add(topPanel, BorderLayout.NORTH);
        
        // Center: Tabbed pane
        tabbedPane = new JTabbedPane();
        tabbedPane.setFont(new Font("Segoe UI", Font.BOLD, 16));
        tabbedPane.setBackground(new Color(40, 40, 40));
        tabbedPane.setForeground(Color.WHITE);
        
        // Single-player tab
        JPanel singlePanel = createSinglePlayerPanel();
        tabbedPane.addTab("🎮 Single Player", singlePanel);
        
        // Multiplayer tab
        JPanel multiPanel = createMultiPlayerPanel();
        tabbedPane.addTab("👥 Multiplayer", multiPanel);
        
        add(tabbedPane, BorderLayout.CENTER);
        
        // Bottom panel
        JPanel bottomPanel = createBottomPanel();
        add(bottomPanel, BorderLayout.SOUTH);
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
        
        JLabel titleLabel = new JLabel("📜 Game History", SwingConstants.CENTER);
        titleLabel.setFont(new Font("Segoe UI Emoji", Font.BOLD, 28));
        titleLabel.setForeground(new Color(255, 215, 0));
        
        JPanel controlPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        controlPanel.setOpaque(false);
        
        JLabel limitLabel = new JLabel("Show:");
        limitLabel.setForeground(Color.WHITE);
        limitLabel.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        
        limitComboBox = new JComboBox<>(new String[]{"10", "25", "50", "100", "All"});
        limitComboBox.setSelectedItem("50");
        limitComboBox.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        limitComboBox.addActionListener(e -> refreshCurrentTab());
        
        refreshBtn = createStyledButton("🔄 Refresh", new Color(0, 150, 200));
        refreshBtn.addActionListener(e -> refreshCurrentTab());
        
        controlPanel.add(limitLabel);
        controlPanel.add(limitComboBox);
        controlPanel.add(refreshBtn);
        
        panel.add(backBtn, BorderLayout.WEST);
        panel.add(titleLabel, BorderLayout.CENTER);
        panel.add(controlPanel, BorderLayout.EAST);
        
        return panel;
    }
    
    private JPanel createSinglePlayerPanel() {
        JPanel panel = new JPanel(new BorderLayout(5, 5));
        panel.setBackground(new Color(40, 40, 40));
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        
        // Table
        singleTableModel = new DefaultTableModel(
            new Object[]{"#", "Date & Time", "Score"}, 0
        ) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        
        singleTable = createStyledTable(singleTableModel);
        
        JScrollPane scrollPane = new JScrollPane(singleTable);
        scrollPane.setOpaque(false);
        scrollPane.getViewport().setOpaque(false);
        scrollPane.setBorder(BorderFactory.createLineBorder(new Color(0, 200, 100), 2));
        
        // Info label
        JLabel infoLabel = new JLabel("💡 Your single-player game history", SwingConstants.CENTER);
        infoLabel.setFont(new Font("Segoe UI Emoji", Font.ITALIC, 12));
        infoLabel.setForeground(new Color(150, 150, 150));
        infoLabel.setBorder(BorderFactory.createEmptyBorder(5, 0, 0, 0));
        
        panel.add(scrollPane, BorderLayout.CENTER);
        panel.add(infoLabel, BorderLayout.SOUTH);
        
        return panel;
    }
    
    private JPanel createMultiPlayerPanel() {
        JPanel panel = new JPanel(new BorderLayout(5, 5));
        panel.setBackground(new Color(40, 40, 40));
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        
        // Table
        multiTableModel = new DefaultTableModel(
            new Object[]{"#", "Date & Time", "Room Code", "Score", "Details"}, 0
        ) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        
        multiTable = createStyledTable(multiTableModel);
        
        // Add mouse listener for details column
        multiTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int row = multiTable.rowAtPoint(e.getPoint());
                int col = multiTable.columnAtPoint(e.getPoint());
                
                // Column 4 is "Details"
                if (col == 4 && row >= 0) {
                    Object sessionIdObj = multiTable.getModel().getValueAt(row, 0);
                    if (sessionIdObj != null) {
                        int sessionId = Integer.parseInt(sessionIdObj.toString());
                        showSessionDetails(sessionId);
                    }
                }
            }
        });
        
        JScrollPane scrollPane = new JScrollPane(multiTable);
        scrollPane.setOpaque(false);
        scrollPane.getViewport().setOpaque(false);
        scrollPane.setBorder(BorderFactory.createLineBorder(new Color(255, 165, 0), 2));
        
        // Info label
        JLabel infoLabel = new JLabel("💡 Click 'View' to see all players in that match", SwingConstants.CENTER);
        infoLabel.setFont(new Font("Segoe UI Emoji", Font.ITALIC, 12));
        infoLabel.setForeground(new Color(150, 150, 150));
        infoLabel.setBorder(BorderFactory.createEmptyBorder(5, 0, 0, 0));
        
        panel.add(scrollPane, BorderLayout.CENTER);
        panel.add(infoLabel, BorderLayout.SOUTH);
        
        return panel;
    }
    
    private JTable createStyledTable(DefaultTableModel model) {
        JTable table = new JTable(model);
        table.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        table.setRowHeight(35);
        table.setBackground(new Color(50, 50, 50));
        table.setForeground(Color.WHITE);
        table.setSelectionBackground(new Color(100, 100, 150));
        table.setSelectionForeground(Color.WHITE);
        table.setGridColor(new Color(80, 80, 80));
        table.setShowGrid(true);
        
        // Header
        JTableHeader header = table.getTableHeader();
        header.setFont(new Font("Segoe UI", Font.BOLD, 15));
        header.setBackground(new Color(40, 40, 40));
        header.setForeground(new Color(255, 215, 0));
        header.setPreferredSize(new Dimension(0, 40));
        
        // Center alignment
        DefaultTableCellRenderer centerRenderer = new DefaultTableCellRenderer();
        centerRenderer.setHorizontalAlignment(SwingConstants.CENTER);
        for (int i = 0; i < table.getColumnCount(); i++) {
            table.getColumnModel().getColumn(i).setCellRenderer(centerRenderer);
        }
        
        // Special renderer for "Details" button
        if (table.getColumnCount() == 5) {
            table.getColumnModel().getColumn(4).setCellRenderer(new ButtonRenderer());
        }
        
        return table;
    }
    
    private JPanel createBottomPanel() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 5));
        panel.setOpaque(false);
        
        JLabel statsLabel = new JLabel("📊 Total Games: Loading...");
        statsLabel.setFont(new Font("Segoe UI Emoji", Font.BOLD, 14));
        statsLabel.setForeground(new Color(200, 200, 200));
        
        panel.add(statsLabel);
        
        return panel;
    }
    
    private JButton createStyledButton(String text, Color color) {
        JButton btn = new JButton(text);
        btn.setFont(new Font("Segoe UI Emoji", Font.BOLD, 13));
        //btn.setForeground(Color.WHITE);
        btn.setBackground(new Color(60, 60, 60));
        btn.setFocusPainted(false);
        btn.setPreferredSize(new Dimension(120, 35));
        btn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        
        btn.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(color, 2),
            BorderFactory.createEmptyBorder(5, 10, 5, 10)
        ));
        
        btn.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                btn.setBackground(color);
            }
            
            @Override
            public void mouseExited(MouseEvent e) {
                btn.setBackground(new Color(60, 60, 60));
            }
        });
        
        return btn;
    }
    
    private void setupCallbacks() {
        client.setHistoryCallback(new Client.HistoryCallback() {
            @Override
            public void onHistoryReceived(String gameType, List<Client.HistoryRecord> history) {
                if ("single".equals(gameType)) {
                    updateSinglePlayerTable(history);
                } else if ("multiplayer".equals(gameType)) {
                    updateMultiPlayerTable(history);
                }
            }
            
            @Override
            public void onSessionDetailsReceived(List<Client.SessionPlayer> players) {
                showSessionDetailsDialog(players);
            }
        });
    }
    
    private void loadHistory(String gameType, int limit) {
        client.sendGetHistory(gameType, limit);
    }
    
    private void refreshCurrentTab() {
        String limitStr = (String) limitComboBox.getSelectedItem();
        int limit = "All".equals(limitStr) ? 1000 : Integer.parseInt(limitStr);
        
        int selectedTab = tabbedPane.getSelectedIndex();
        if (selectedTab == 0) {
            loadHistory("single", limit);
        } else {
            loadHistory("multiplayer", limit);
        }
    }
    
    private void updateSinglePlayerTable(List<Client.HistoryRecord> history) {
        singleTableModel.setRowCount(0);
        
        if (history.isEmpty()) {
            singleTableModel.addRow(new Object[]{"", "No games played yet", ""});
            return;
        }
        
        for (int i = 0; i < history.size(); i++) {
            Client.HistoryRecord record = history.get(i);
            singleTableModel.addRow(new Object[]{
                record.sessionId,
                formatTimestamp(record.timestamp),
                record.score
            });
        }
    }
    
    private void updateMultiPlayerTable(List<Client.HistoryRecord> history) {
        multiTableModel.setRowCount(0);
        
        if (history.isEmpty()) {
            multiTableModel.addRow(new Object[]{"", "No games played yet", "", "", ""});
            return;
        }
        
        for (int i = 0; i < history.size(); i++) {
            Client.HistoryRecord record = history.get(i);
            multiTableModel.addRow(new Object[]{
                record.sessionId,
                formatTimestamp(record.timestamp),
                record.roomCode != null ? record.roomCode : "N/A",
                record.score,
                "View"
            });
        }
    }
    
    private void showSessionDetails(int sessionId) {
        client.sendGetSessionDetails(sessionId);
    }
    
    private void showSessionDetailsDialog(List<Client.SessionPlayer> players) {
        JDialog dialog = new JDialog((Frame) SwingUtilities.getWindowAncestor(this), "Session Details", true);
        dialog.setLayout(new BorderLayout(10, 10));
        dialog.setSize(400, 300);
        dialog.setLocationRelativeTo(this);
        dialog.getContentPane().setBackground(new Color(40, 40, 40));
        
        // Title
        JLabel titleLabel = new JLabel("🏆 Match Results", SwingConstants.CENTER);
        titleLabel.setFont(new Font("Segoe UI Emoji", Font.BOLD, 20));
        titleLabel.setForeground(new Color(255, 215, 0));
        titleLabel.setBorder(BorderFactory.createEmptyBorder(10, 0, 10, 0));
        dialog.add(titleLabel, BorderLayout.NORTH);
        
        // Table
        DefaultTableModel detailsModel = new DefaultTableModel(
            new Object[]{"Rank", "Player", "Score"}, 0
        ) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        
        for (int i = 0; i < players.size(); i++) {
            Client.SessionPlayer player = players.get(i);
            String rank;
            if (i == 0) rank = "🥇";
            else if (i == 1) rank = "🥈";
            else if (i == 2) rank = "🥉";
            else rank = String.valueOf(i + 1);
            
            detailsModel.addRow(new Object[]{rank, player.username, player.score});
        }
        
        JTable detailsTable = createStyledTable(detailsModel);
        JScrollPane scrollPane = new JScrollPane(detailsTable);
        scrollPane.setOpaque(false);
        scrollPane.getViewport().setOpaque(false);
        scrollPane.setBorder(BorderFactory.createLineBorder(new Color(255, 215, 0), 2));
        
        JPanel centerPanel = new JPanel(new BorderLayout());
        centerPanel.setOpaque(false);
        centerPanel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        centerPanel.add(scrollPane, BorderLayout.CENTER);
        
        dialog.add(centerPanel, BorderLayout.CENTER);
        
        // Close button
        JButton closeBtn = new JButton("Close");
        closeBtn.setFont(new Font("Segoe UI", Font.BOLD, 14));
        //closeBtn.setForeground(Color.WHITE);
        closeBtn.setBackground(new Color(100, 100, 100));
        closeBtn.setFocusPainted(false);
        closeBtn.addActionListener(e -> dialog.dispose());
        
        JPanel bottomPanel = new JPanel();
        bottomPanel.setOpaque(false);
        bottomPanel.add(closeBtn);
        dialog.add(bottomPanel, BorderLayout.SOUTH);
        
        dialog.setVisible(true);
    }
    
    private String formatTimestamp(String timestamp) {
        try {
            // Remove milliseconds if present
            if (timestamp.contains(".")) {
                timestamp = timestamp.substring(0, timestamp.indexOf("."));
            }
            return timestamp;
        } catch (Exception e) {
            return timestamp;
        }
    }
    
    // Button renderer for "View" button in table
    private class ButtonRenderer extends JButton implements TableCellRenderer {
        public ButtonRenderer() {
            setOpaque(true);
            setFont(new Font("Segoe UI", Font.BOLD, 12));
            setForeground(Color.WHITE);
            setBackground(new Color(0, 150, 200));
            setFocusPainted(false);
            setCursor(new Cursor(Cursor.HAND_CURSOR));
        }
        
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                boolean isSelected, boolean hasFocus, int row, int column) {
            setText((value == null) ? "" : value.toString());
            return this;
        }
    }
}