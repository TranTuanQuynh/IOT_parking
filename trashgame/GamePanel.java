
package trashgame;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.util.ArrayList;
import java.util.Random;

public class GamePanel extends JPanel implements ActionListener, KeyListener {
    private Timer timer;
    private MainFrame parent;
    private ArrayList<TrashItem> items = new ArrayList<>();
    private Bin organicBin, inorganicBin, recyclableBin;
    private int score = 0;
    private int lives = 3;
    private Random rand = new Random();
    private int spawnCounter = 0;
    private int spawnInterval = 100;
    private boolean gameOver = false;
    private int panelWidth = 1000;
    private int panelHeight = 650;
    private int fallSpeedTimer = 0;
    
    private String username;
    private Integer sessionId;
    private boolean isMultiplayer;
    
    private int binSpacing = 10;
    
    private BufferedImage backgroundImage;
    
    private static final String[] BACKGROUND_PATHS = {
        "/resources/background_gamepanel_1.png",
        "/resources/background_gamepanel_2.png",
        "/resources/background_gamepanel_3.png",
        "/resources/background_gamepanel_4.png",
        "/resources/background_gamepanel_5.png"
    };

    public GamePanel(MainFrame frame, Integer sessionId) {
        this.parent = frame;
        this.username = frame.getCurrentUsername();
        this.sessionId = sessionId;
        this.isMultiplayer = (sessionId != null);
        
        setPreferredSize(new Dimension(panelWidth, panelHeight));
        setLayout(null);
        
        loadRandomBackground();
        
        setFocusable(true);
        addKeyListener(new KeyHandler());

        int startX = 100;
        organicBin = new Bin(startX, panelHeight - 90, "organic");
        inorganicBin = new Bin(organicBin.getX() + organicBin.getWidth() + binSpacing, panelHeight - 90, "inorganic");
        recyclableBin = new Bin(inorganicBin.getX() + inorganicBin.getWidth() + binSpacing, panelHeight - 90, "recyclable");
        
        timer = new Timer(20, this);
        timer.start();
        
        System.out.println("🎮 GamePanel started - Session: " + sessionId + ", Multiplayer: " + isMultiplayer);
    }
    
    private void loadRandomBackground() {
        int randomIndex = rand.nextInt(BACKGROUND_PATHS.length);
        String selectedPath = BACKGROUND_PATHS[randomIndex];
        System.out.println("🎲 Random background: #" + (randomIndex + 1) + " - " + selectedPath);
        loadBackgroundImage(selectedPath);
    }
    
    private void loadBackgroundImage(String imagePath) {
        try {
            System.out.println("🖼️ Loading background: " + imagePath);
            
            java.net.URL imageURL = getClass().getResource(imagePath);
            if (imageURL == null) {
                System.err.println("❌ Background not found: " + imagePath);
                tryLoadFallbackBackground(imagePath);
                return;
            }
            
            BufferedImage originalImage = ImageIO.read(imageURL);
            
            if (originalImage != null) {
                backgroundImage = new BufferedImage(
                    originalImage.getWidth(),
                    originalImage.getHeight(),
                    BufferedImage.TYPE_INT_RGB
                );
                
                Graphics2D g = backgroundImage.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, 
                                   RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.drawImage(originalImage, 0, 0, null);
                g.dispose();
                
                System.out.println("✅ Background loaded successfully!");
            }
            
        } catch (Exception e) {
            System.err.println("❌ Error loading background: " + e.getMessage());
            tryLoadFallbackBackground(imagePath);
        }
    }
    
    private void tryLoadFallbackBackground(String failedPath) {
        System.out.println("🔄 Trying fallback background...");
        
        for (String path : BACKGROUND_PATHS) {
            if (!path.equals(failedPath)) {
                try {
                    java.net.URL imageURL = getClass().getResource(path);
                    if (imageURL != null) {
                        BufferedImage originalImage = ImageIO.read(imageURL);
                        if (originalImage != null) {
                            backgroundImage = new BufferedImage(
                                originalImage.getWidth(),
                                originalImage.getHeight(),
                                BufferedImage.TYPE_INT_RGB
                            );
                            
                            Graphics2D g = backgroundImage.createGraphics();
                            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, 
                                               RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                            g.drawImage(originalImage, 0, 0, null);
                            g.dispose();
                            
                            System.out.println("✅ Fallback background loaded: " + path);
                            return;
                        }
                    }
                } catch (Exception e) {
                    // Continue trying
                }
            }
        }
        
        createDefaultBackground();
    }
    
    private void createDefaultBackground() {
        backgroundImage = new BufferedImage(panelWidth, panelHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = backgroundImage.createGraphics();
        
        GradientPaint gradient = new GradientPaint(
            0, 0, new Color(135, 206, 235),
            0, panelHeight, new Color(34, 139, 34)
        );
        g.setPaint(gradient);
        g.fillRect(0, 0, panelWidth, panelHeight);
        
        g.dispose();
        System.out.println("✅ Default gradient background created");
    }
    
    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        
        // Draw background
        if (backgroundImage != null) {
            g2.drawImage(backgroundImage, 0, 0, panelWidth, panelHeight, null);
        } else {
            g2.setColor(new Color(135, 206, 235));
            g2.fillRect(0, 0, panelWidth, panelHeight);
        }
        
        // Draw game over
        if (gameOver) {
            g2.setColor(new Color(0, 0, 0, 150));
            g2.fillRect(0, 0, panelWidth, panelHeight);
            
            g2.setColor(Color.WHITE);
            g2.setFont(new Font("Segoe UI", Font.BOLD, 48));
            String gameOverText = "Game Over!";
            FontMetrics fm = g2.getFontMetrics();
            int textWidth = fm.stringWidth(gameOverText);
            g2.drawString(gameOverText, (panelWidth - textWidth) / 2, panelHeight / 2 - 30);
            
            g2.setFont(new Font("Segoe UI", Font.PLAIN, 32));
            String scoreText = "Score: " + score;
            textWidth = fm.stringWidth(scoreText);
            g2.drawString(scoreText, (panelWidth - textWidth) / 2, panelHeight / 2 + 20);
            
            return;
        }

        // Draw bins
        organicBin.draw(g);
        inorganicBin.draw(g);
        recyclableBin.draw(g);

        // Draw trash items
        for (TrashItem item : items) {
            item.draw(g);
        }

        // Draw UI
        drawUI(g2);
    }
    
    private void drawUI(Graphics2D g2) {
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, 
                           RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        
        int uiPadding = 10;
        int uiX = uiPadding;
        int uiY = uiPadding;
        int uiWidth = 180;
        int uiHeight = isMultiplayer ? 90 : 70;
        
        g2.setColor(new Color(0, 0, 0, 120));
        g2.fillRoundRect(uiX, uiY, uiWidth, uiHeight, 15, 15);
        
        g2.setColor(new Color(255, 255, 255, 180));
        g2.setStroke(new BasicStroke(2));
        g2.drawRoundRect(uiX, uiY, uiWidth, uiHeight, 15, 15);
        
        g2.setFont(new Font("Segoe UI", Font.BOLD, 20));
        
        String scoreText = "Score: " + score;
        drawTextWithShadow(g2, scoreText, uiX + 15, uiY + 30);
        
        String livesText = "Lives: " + lives;
        drawTextWithShadow(g2, livesText, uiX + 15, uiY + 55);
        
        if (isMultiplayer) {
            g2.setFont(new Font("Segoe UI", Font.PLAIN, 14));
            drawTextWithShadow(g2, "👥 Multiplayer", uiX + 15, uiY + 80);
        }
    }
    
    private void drawTextWithShadow(Graphics2D g2, String text, int x, int y) {
        g2.setColor(new Color(0, 0, 0, 150));
        g2.drawString(text, x + 2, y + 2);
        
        g2.setColor(Color.WHITE);
        g2.drawString(text, x, y);
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        if (gameOver) return;

        spawnCounter++;
        if (spawnCounter >= spawnInterval) {
            boolean angled = (score >= 0);
            int binStartX = organicBin.getX();
            int binEndX = recyclableBin.getX() + recyclableBin.getWidth();
            TrashItem newItem = new TrashItem(panelWidth, panelHeight, binStartX, binEndX, angled, score);
            items.add(newItem);
            spawnCounter = 0;
        }

        if (fallSpeedTimer > 0 && fallSpeedTimer % 1500 == 0 && spawnInterval > 30) {
            spawnInterval -= 10;
        }

        for (TrashItem item : items) item.fall();

        fallSpeedTimer++;
        if (fallSpeedTimer > 500) {
            for (TrashItem item : items) item.increaseSpeed();
            fallSpeedTimer = 0;
        }

        checkCollisions();

        items.removeIf(item -> {
            if (item.getY() > panelHeight) {
                if (!"bomb".equals(item.getType())) {
                    lives--;
                    if (lives <= 0) endGame();
                }
                return true;
            }
            return false;
        });

        repaint();
    }
    
    public void cleanup() {
        if (timer != null && timer.isRunning()) {
            timer.stop();
            System.out.println("⏸️ Timer stopped");
        }
        gameOver = true;
    }

    private void checkCollisions() {
        java.util.List<TrashItem> toRemove = new java.util.ArrayList<>();

        for (TrashItem item : items) {
            if (item.getY() + 20 >= organicBin.getY()) {
                if ("bomb".equals(item.getType())) {
                    if (checkBinCollision(item, organicBin) ||
                        checkBinCollision(item, inorganicBin) ||
                        checkBinCollision(item, recyclableBin)) {
                        score = Math.max(0, score - 1);
                        lives--;
                        if (lives <= 0) endGame();
                    }
                    toRemove.add(item);
                    continue;
                }

                boolean matched = false;
                if (checkBinCollision(item, organicBin) && "organic".equals(item.getType())) {
                    score++;
                    matched = true;
                } else if (checkBinCollision(item, inorganicBin) && "inorganic".equals(item.getType())) {
                    score++;
                    matched = true;
                } else if (checkBinCollision(item, recyclableBin) && "recyclable".equals(item.getType())) {
                    score++;
                    matched = true;
                }

                if (!matched) {
                    lives--;
                    if (lives <= 0) endGame();
                }
                toRemove.add(item);
            }
        }
        items.removeAll(toRemove);
    }

    private boolean checkBinCollision(TrashItem item, Bin bin) {
        return item.getX() + 20 > bin.getX()
                && item.getX() < bin.getX() + bin.getWidth();
    }

    private void endGame() {
        if (gameOver) return;
        gameOver = true;
        if (timer != null) timer.stop();
        
        System.out.println("🏁 Game ended - Score: " + score);
        
        SwingUtilities.invokeLater(() -> parent.showControlPanel(score));
    }

    private void moveBlockBy(int deltaX) {
        int binWidth = organicBin.getWidth();
        int blockWidth = 3 * binWidth + 2 * binSpacing;
        int newOrganicX = organicBin.getX() + deltaX;

        if (newOrganicX < 0) newOrganicX = 0;
        if (newOrganicX + blockWidth > panelWidth) newOrganicX = panelWidth - blockWidth;

        organicBin.setX(newOrganicX);
        inorganicBin.setX(newOrganicX + binWidth + binSpacing);
        recyclableBin.setX(newOrganicX + 2 * (binWidth + binSpacing));
    }

    @Override
    public void keyTyped(KeyEvent e) {}

    @Override
    public void keyPressed(KeyEvent e) {}

    @Override
    public void keyReleased(KeyEvent e) {}

    private class KeyHandler implements KeyListener {
        @Override
        public void keyPressed(KeyEvent e) {
            if (gameOver) return;
            int key = e.getKeyCode();
            if (key == KeyEvent.VK_LEFT) {
                moveBlockBy(-10);
            } else if (key == KeyEvent.VK_RIGHT) {
                moveBlockBy(+10);
            } else if (key == KeyEvent.VK_DOWN) {
                for (TrashItem item : items) item.increaseSpeed();
            }
        }
        
        @Override public void keyTyped(KeyEvent e) {}
        @Override public void keyReleased(KeyEvent e) {}
    }
}
