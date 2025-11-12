
package trashgame;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
// Thêm các import cần thiết
import java.awt.RenderingHints;
import javax.swing.AbstractButton;
import javax.swing.ButtonModel;

public class LoginPanel extends JPanel {
    private JTextField usernameField = new JTextField(20);
    private JPasswordField passwordField = new JPasswordField(20);
    private JButton loginButton = new JButton("LOGIN");
    private JButton registerButton = new JButton("REGISTER");
    private MainFrame frame;
    private Client client;

    private Image backgroundImage;
    private Image logoImage;

    public LoginPanel(MainFrame frame, Client client) {
        this.frame = frame;
        this.client = client;

        // Load ảnh
        try {
            backgroundImage = new ImageIcon(getClass().getResource("/resources/background.png")).getImage();
        } catch (Exception e) {
            System.err.println("Không tìm thấy ảnh background! Dùng nền gradient.");
            // Sửa lỗi: Dùng getResource thay vì đường dẫn file cứng
        }
        try {
            logoImage = new ImageIcon(getClass().getResource("/resources/logo.png")).getImage();
        } catch (Exception e) {
            System.err.println("Không tìm thấy ảnh logo!");
        }

        setLayout(new BorderLayout());
        setOpaque(false);

        // Panel trung tâm
        JPanel mainPanel = new JPanel(new GridBagLayout());
        mainPanel.setOpaque(false);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(15, 15, 15, 15);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.anchor = GridBagConstraints.CENTER;
        int row = 0;

        // Logo
        if (logoImage != null) {
            JLabel logo = new JLabel(new ImageIcon(logoImage.getScaledInstance(130, 130, Image.SCALE_SMOOTH)));
            gbc.gridx = 0;
            gbc.gridy = row++;
            gbc.gridwidth = 2;
            mainPanel.add(logo, gbc);
        }

        // Tiêu đề neon
        JLabel title = new JLabel("⚡ TRASH GAME LOGIN ⚡");
        title.setFont(loadGameFont(30));
        title.setForeground(new Color(0, 255, 255));
        title.setHorizontalAlignment(SwingConstants.CENTER);
        gbc.gridy = row++;
        gbc.gridwidth = 2;
        mainPanel.add(title, gbc);

        // Form
        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        GridBagConstraints fgbc = new GridBagConstraints();
        fgbc.insets = new Insets(10, 10, 10, 10);
        fgbc.fill = GridBagConstraints.HORIZONTAL;

        JLabel userLabel = new JLabel("USERNAME:");
        styleLabel(userLabel);
        fgbc.gridx = 0;
        fgbc.gridy = 0;
        form.add(userLabel, fgbc);
        fgbc.gridx = 1;
        styleField(usernameField);
        form.add(usernameField, fgbc);

        JLabel passLabel = new JLabel("PASSWORD:");
        styleLabel(passLabel);
        fgbc.gridx = 0;
        fgbc.gridy = 1;
        form.add(passLabel, fgbc);
        fgbc.gridx = 1;
        styleField(passwordField);
        form.add(passwordField, fgbc);

        gbc.gridy = row++;
        mainPanel.add(form, gbc);

        // Buttons
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.CENTER, 20, 10));
        buttons.setOpaque(false);
        // Thay đổi màu sắc một chút cho "gamey" hơn
        styleButton(loginButton, new Color(0, 180, 80), new Color(0, 220, 120)); // Green
        styleButton(registerButton, new Color(80, 120, 255), new Color(100, 140, 255)); // Blue
        buttons.add(loginButton);
        buttons.add(registerButton);

        gbc.gridy = row++;
        mainPanel.add(buttons, gbc);

        add(mainPanel, BorderLayout.CENTER);

        // Sự kiện
        loginButton.addActionListener(e -> doLogin());
        registerButton.addActionListener(e -> doRegister());
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2d = (Graphics2D) g;
        if (backgroundImage != null) {
            g2d.drawImage(backgroundImage, 0, 0, getWidth(), getHeight(), this);
        } else {
            GradientPaint gp = new GradientPaint(0, 0,
                    new Color(10, 0, 30),
                    getWidth(), getHeight(),
                    new Color(30, 0, 60));
            g2d.setPaint(gp);
            g2d.fillRect(0, 0, getWidth(), getHeight());
        }

        // Hiệu ứng viền sáng bên ngoài (nhẹ)
        g2d.setColor(new Color(0, 255, 255, 60));
        g2d.setStroke(new BasicStroke(4));
        g2d.drawRect(2, 2, getWidth() - 4, getHeight() - 4);
    }

    private void styleLabel(JLabel label) {
        label.setFont(loadGameFont(16));
        label.setForeground(new Color(0, 255, 255));
    }

    private void styleField(JComponent field) {
        field.setFont(new Font("Segoe UI", Font.PLAIN, 16));
        field.setBackground(new Color(20, 20, 30, 220));
        field.setForeground(Color.WHITE);
        field.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0, 255, 255), 2),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)
        ));
        field.setPreferredSize(new Dimension(230, 40));
        if (field instanceof JTextField)
            ((JTextField) field).setCaretColor(Color.CYAN);
        if (field instanceof JPasswordField)
            ((JPasswordField) field).setCaretColor(Color.CYAN);
    }

    // ========== PHẦN CODE ĐƯỢC CẬP NHẬT ==========
    private void styleButton(JButton btn, Color normal, Color hover) {
        btn.setFont(loadGameFont(16));
        btn.setForeground(Color.WHITE); // Chữ luôn màu trắng
        btn.setFocusPainted(false);
        btn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        btn.setPreferredSize(new Dimension(150, 45));

        // Rất quan trọng: Tắt chế độ vẽ mặc định của Swing
        // Để phần setUI() bên dưới toàn quyền kiểm soát
        btn.setContentAreaFilled(false);
        btn.setOpaque(false);
        btn.setBorderPainted(false); // Không vẽ border mặc định

        // Set màu nền cơ bản
        btn.setBackground(normal);

        // Mouse listener CHỈ CẦN set màu nền
        // Giao diện (UI) sẽ tự đọc màu này và đọc trạng thái (hover, press)
        btn.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                btn.setBackground(hover);
            }

            @Override
            public void mouseExited(MouseEvent e) {
                btn.setBackground(normal);
            }

            @Override
            public void mousePressed(MouseEvent e) {
                btn.setBackground(hover.darker());
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                // Nếu thả chuột khi vẫn còn trên nút, quay lại màu hover
                if (btn.getBounds().contains(e.getPoint())) {
                    btn.setBackground(hover);
                } else {
                    btn.setBackground(normal);
                }
            }
        });

        // Tùy chỉnh UI (giao diện) của nút
        btn.setUI(new javax.swing.plaf.basic.BasicButtonUI() {
            @Override
            public void paint(Graphics g, JComponent c) {
                Graphics2D g2 = (Graphics2D) g.create();
                // Bật chế độ khử răng cưa cho đẹp
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

                AbstractButton b = (AbstractButton) c;
                ButtonModel model = b.getModel();

                int w = c.getWidth();
                int h = c.getHeight();

                // 1. Vẽ nền Gradient
                // Lấy màu hiện tại (đã được MouseAdapter set)
                Color baseColor = b.getBackground();
                Color top = baseColor;
                Color bottom = baseColor.darker();

                GradientPaint gp = new GradientPaint(0, 0, top, 0, h, bottom);
                g2.setPaint(gp);
                g2.fillRoundRect(0, 0, w, h, 15, 15); // Vẽ bo góc

                // 2. Vẽ viền (Border) - thay đổi theo trạng thái
                Color borderColor;
                float borderWidth;

                if (model.isPressed()) {
                    borderColor = Color.WHITE; // Nhấn thì viền trắng
                    borderWidth = 3f;
                } else if (model.isRollover()) { // Rollover = hover
                    borderColor = new Color(255, 255, 255, 220); // Hover thì viền trắng mờ
                    borderWidth = 3f;
                } else {
                    borderColor = new Color(0, 255, 255, 180); // Mặc định viền Cyan
                    borderWidth = 2f;
                }

                g2.setColor(borderColor);
                g2.setStroke(new BasicStroke(borderWidth));
                // Vẽ viền thụt vào 1 chút cho đẹp
                int inset = (int) (borderWidth / 2);
                g2.drawRoundRect(inset, inset, w - (int) borderWidth, h - (int) borderWidth, 15, 15);


                // 3. Vẽ chữ (Text) - VỚI BÓNG ĐỔ (giải quyết vấn đề của bạn)
                FontMetrics fm = g2.getFontMetrics();
                String text = btn.getText();
                int textWidth = fm.stringWidth(text);
                int textHeight = fm.getAscent();

                int x = (w - textWidth) / 2;
                int y = (h - fm.getAscent()) / 2 + fm.getAscent() - 2;

                // Vẽ bóng (màu đen mờ, lệch 1px)
                g2.setColor(new Color(0, 0, 0, 100));
                g2.drawString(text, x + 1, y + 1);

                // Vẽ chữ chính (màu trắng)
                g2.setColor(b.getForeground()); // Lấy màu chữ đã set (Color.WHITE)
                g2.drawString(text, x, y);

                g2.dispose();
            }
        });
    }
    // ========== HẾT PHẦN CODE CẬP NHẬT ==========


    private Font loadGameFont(float size) {
        try {
            // Sửa lỗi: Dùng getResourceAsStream
            Font font = Font.createFont(Font.TRUETYPE_FONT,
                    getClass().getResourceAsStream("/resources/Orbitron.ttf"));
            return font.deriveFont(Font.BOLD, size);
        } catch (Exception e) {
            System.err.println("Không load được font Orbitron, dùng font dự phòng.");
            return new Font("Segoe UI", Font.BOLD, (int) size);
        }
    }

    // Giữ nguyên logic login/register
    private void doLogin() {
        String user = usernameField.getText().trim();
        String pass = new String(passwordField.getPassword()).trim();
        if (user.isEmpty() || pass.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Please enter all fields!");
            return;
        }
        if (client != null) {
            client.setLoginCallback(new Client.LoginCallback() {
                @Override
                public void onLoginSuccess(int userId, String username) {
                    JOptionPane.showMessageDialog(LoginPanel.this, "✅ Login successful!");
                    frame.setCurrentUser(userId);
                    frame.setCurrentUsername(username);
                    frame.showModeSelection();
                }
                @Override
                public void onLoginFail(String error) {
                    JOptionPane.showMessageDialog(LoginPanel.this, "❌ " + error);
                    usernameField.setText("");
                    passwordField.setText("");
                }
            });
            client.sendLogin(user, pass);
        } else {
            JOptionPane.showMessageDialog(this, "Server offline!");
        }
    }

    private void doRegister() {
        String user = usernameField.getText().trim();
        String pass = new String(passwordField.getPassword()).trim();
        if (user.isEmpty() || pass.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Please enter all fields!");
            return;
        }
        if (client != null) {
            client.setRegisterCallback(new Client.RegisterCallback() {
                @Override
                public void onRegisterSuccess(String username) {
                    SwingUtilities.invokeLater(() -> {
                        JOptionPane.showMessageDialog(LoginPanel.this, "✅ Registration successful! Please login.");
                        usernameField.setText(user);
                        passwordField.setText(pass);
                    });
                }
                @Override
                public void onRegisterFail(String error) {
                    SwingUtilities.invokeLater(() -> {
                        JOptionPane.showMessageDialog(LoginPanel.this, "❌ " + error);
                    });
                }
            });
            client.sendRegister(user, pass);
        } else {
            JOptionPane.showMessageDialog(this, "Server offline!");
        }
    }
}