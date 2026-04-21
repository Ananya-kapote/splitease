package splitease.ui;

import splitease.auth.AuthUser;
import splitease.auth.SupabaseAuth;
import splitease.auth.SupabaseAuth.AuthException;

import javax.swing.*;
import javax.swing.border.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.RoundRectangle2D;

/**
 * Login / Sign-Up window shown before the main application.
 * Uses email + password auth via Supabase.
 * Users can sign up with any email address, including Gmail.
 */
public class AuthFrame extends JFrame {

    // ── Design tokens (kept in sync with MainFrame) ──────────
    private static final Color BG_DARK    = new Color(219, 234, 254);
    private static final Color BG_CARD    = new Color(239, 246, 255);
    private static final Color BG_INPUT   = new Color(255, 255, 255);
    private static final Color ACCENT     = new Color(37, 99, 235);
    private static final Color ACCENT_DK  = new Color(29, 78, 216);
    private static final Color DANGER     = new Color(220, 38, 38);
    private static final Color SUCCESS    = new Color(22, 163, 74);
    private static final Color TEXT_PRI   = new Color(15, 23, 42);
    private static final Color TEXT_SEC   = new Color(71, 85, 105);
    private static final Color TEXT_HINT  = new Color(148, 163, 184);
    private static final Color BORDER_COL = new Color(186, 230, 253);

    private static final Font FONT_BIG    = new Font("SansSerif", Font.BOLD,  24);
    private static final Font FONT_MED    = new Font("SansSerif", Font.BOLD,  14);
    private static final Font FONT_NORM   = new Font("SansSerif", Font.PLAIN, 13);
    private static final Font FONT_SMALL  = new Font("SansSerif", Font.PLAIN, 11);

    // ── Auth backend ─────────────────────────────────────────
    private final SupabaseAuth auth = new SupabaseAuth();

    // ── Card layout switching ────────────────────────────────
    private static final String CARD_LOGIN  = "LOGIN";
    private static final String CARD_SIGNUP = "SIGNUP";
    private CardLayout cardLayout;
    private JPanel cardPanel;

    // ── Shared error labels ───────────────────────────────────
    private JLabel loginErrLbl;
    private JLabel signupErrLbl;

    public AuthFrame() {
        setTitle("SplitEase — Sign In");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(440, 680);
        setMinimumSize(new Dimension(400, 640));
        setLocationRelativeTo(null);

        getContentPane().setBackground(BG_DARK);
        setLayout(new BorderLayout());

        add(buildHeader(), BorderLayout.NORTH);

        cardLayout = new CardLayout();
        cardPanel  = new JPanel(cardLayout);
        cardPanel.setOpaque(false);
        cardPanel.add(buildLoginPanel(),  CARD_LOGIN);
        cardPanel.add(buildSignupPanel(), CARD_SIGNUP);
        add(cardPanel, BorderLayout.CENTER);

        setVisible(true);
    }

    // ════════════════════════════════════════════════════════
    //  HEADER
    // ════════════════════════════════════════════════════════
    private JPanel buildHeader() {
        JPanel hdr = new JPanel();
        hdr.setLayout(new BoxLayout(hdr, BoxLayout.Y_AXIS));
        hdr.setBackground(BG_DARK);
        hdr.setBorder(new EmptyBorder(40, 0, 20, 0));

        // App logo circle
        JLabel logo = new JLabel("S") {
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                GradientPaint gp = new GradientPaint(0, 0, ACCENT, getWidth(), getHeight(), ACCENT_DK);
                g2.setPaint(gp);
                g2.fillOval(0, 0, getWidth(), getHeight());
                g2.dispose();
                super.paintComponent(g);
            }
        };
        logo.setFont(new Font("SansSerif", Font.BOLD, 28));
        logo.setForeground(Color.WHITE);
        logo.setHorizontalAlignment(SwingConstants.CENTER);
        logo.setVerticalAlignment(SwingConstants.CENTER);
        logo.setPreferredSize(new Dimension(56, 56));
        logo.setMaximumSize(new Dimension(56, 56));
        logo.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel appName = label("SplitEase", FONT_BIG, TEXT_PRI);
        appName.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel sub = label("Split expenses, not friendships.", FONT_NORM, TEXT_HINT);
        sub.setAlignmentX(Component.CENTER_ALIGNMENT);

        hdr.add(logo);
        hdr.add(Box.createVerticalStrut(10));
        hdr.add(appName);
        hdr.add(Box.createVerticalStrut(4));
        hdr.add(sub);
        return hdr;
    }

    // ════════════════════════════════════════════════════════
    //  LOGIN PANEL
    // ════════════════════════════════════════════════════════
    private JPanel buildLoginPanel() {
        JPanel outer = new JPanel(new GridBagLayout());
        outer.setOpaque(false);

        JPanel card = card();
        card.setBorder(new CompoundBorder(
            new LineBorder(BORDER_COL, 1, true),
            new EmptyBorder(28, 28, 24, 28)
        ));

        JLabel title = label("Welcome back", FONT_MED, TEXT_PRI);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel subtitle = label("Sign in to your account", FONT_SMALL, TEXT_HINT);
        subtitle.setAlignmentX(Component.CENTER_ALIGNMENT);

        JTextField    tfEmail    = inputField("your@email.com");
        JPasswordField tfPassword = passwordField("••••••••");

        loginErrLbl = label("", FONT_SMALL, DANGER);
        loginErrLbl.setAlignmentX(Component.CENTER_ALIGNMENT);

        JButton btnSignIn = accentButton("Sign In");
        btnSignIn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        btnSignIn.setAlignmentX(Component.CENTER_ALIGNMENT);

        JPanel switchRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 4, 0));
        switchRow.setOpaque(false);
        switchRow.add(label("Don't have an account?", FONT_SMALL, TEXT_SEC));
        JButton goSignUp = linkButton("Sign Up");
        switchRow.add(goSignUp);

        card.add(title);
        card.add(Box.createVerticalStrut(2));
        card.add(subtitle);
        card.add(Box.createVerticalStrut(20));
        card.add(fieldRow("Email address", tfEmail));
        card.add(Box.createVerticalStrut(12));
        card.add(fieldRow("Password", tfPassword));
        card.add(Box.createVerticalStrut(6));
        card.add(loginErrLbl);
        card.add(Box.createVerticalStrut(16));
        card.add(btnSignIn);
        card.add(Box.createVerticalStrut(16));
        card.add(switchRow);

        // ── Actions ──────────────────────────────────────────
        Runnable doLogin = () -> {
            loginErrLbl.setText("");
            String email = tfEmail.getText().trim();
            String pass  = new String(tfPassword.getPassword()).trim();
            if (email.isEmpty() || pass.isEmpty()) {
                loginErrLbl.setText("Please fill in all fields.");
                return;
            }
            btnSignIn.setEnabled(false);
            btnSignIn.setText("Signing in…");
            new Thread(() -> {
                try {
                    AuthUser user = auth.signIn(email, pass);
                    auth.insertProfile(user);  // upsert profile so name-based linking works
                    SwingUtilities.invokeLater(() -> openMainFrame(user));
                } catch (AuthException ex) {
                    SwingUtilities.invokeLater(() -> {
                        loginErrLbl.setText(ex.getMessage());
                        btnSignIn.setEnabled(true);
                        btnSignIn.setText("Sign In");
                    });
                } catch (Exception ex) {
                    ex.printStackTrace();
                    SwingUtilities.invokeLater(() -> {
                        loginErrLbl.setText("Error: " + ex.getMessage());
                        btnSignIn.setEnabled(true);
                        btnSignIn.setText("Sign In");
                    });
                }
            }).start();
        };

        btnSignIn.addActionListener(e -> doLogin.run());
        tfEmail.addActionListener(e -> tfPassword.requestFocus());
        tfPassword.addActionListener(e -> doLogin.run());
        goSignUp.addActionListener(e -> {
            loginErrLbl.setText("");
            cardLayout.show(cardPanel, CARD_SIGNUP);
            setTitle("SplitEase — Create Account");
        });

        outer.add(card);
        return outer;
    }

    // ════════════════════════════════════════════════════════
    //  SIGN-UP PANEL
    // ════════════════════════════════════════════════════════
    private JPanel buildSignupPanel() {
        JPanel outer = new JPanel(new GridBagLayout());
        outer.setOpaque(false);

        JPanel card = card();
        card.setBorder(new CompoundBorder(
            new LineBorder(BORDER_COL, 1, true),
            new EmptyBorder(28, 28, 24, 28)
        ));

        JLabel title    = label("Create account", FONT_MED, TEXT_PRI);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel subtitle = label("Use your email to get started", FONT_SMALL, TEXT_HINT);
        subtitle.setAlignmentX(Component.CENTER_ALIGNMENT);

        JTextField     tfName     = inputField("Your full name");
        JTextField     tfEmail    = inputField("you@gmail.com or any email");
        JPasswordField tfPassword = passwordField("at least 6 characters");
        JPasswordField tfConfirm  = passwordField("repeat password");

        signupErrLbl = label("", FONT_SMALL, DANGER);
        signupErrLbl.setAlignmentX(Component.CENTER_ALIGNMENT);

        JButton btnSignUp = accentButton("Create Account");
        btnSignUp.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        btnSignUp.setAlignmentX(Component.CENTER_ALIGNMENT);

        JPanel switchRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 4, 0));
        switchRow.setOpaque(false);
        switchRow.add(label("Already have an account?", FONT_SMALL, TEXT_SEC));
        JButton goLogin = linkButton("Sign In");
        switchRow.add(goLogin);

        card.add(title);
        card.add(Box.createVerticalStrut(2));
        card.add(subtitle);
        card.add(Box.createVerticalStrut(20));
        card.add(fieldRow("Full name", tfName));
        card.add(Box.createVerticalStrut(12));
        card.add(fieldRow("Email address", tfEmail));
        card.add(Box.createVerticalStrut(12));
        card.add(fieldRow("Password", tfPassword));
        card.add(Box.createVerticalStrut(12));
        card.add(fieldRow("Confirm password", tfConfirm));
        card.add(Box.createVerticalStrut(6));
        card.add(signupErrLbl);
        card.add(Box.createVerticalStrut(16));
        card.add(btnSignUp);
        card.add(Box.createVerticalStrut(16));
        card.add(switchRow);

        // ── Actions ──────────────────────────────────────────
        Runnable doSignUp = () -> {
            signupErrLbl.setText("");
            String name  = tfName.getText().trim();
            String email = tfEmail.getText().trim();
            String pass  = new String(tfPassword.getPassword()).trim();
            String conf  = new String(tfConfirm.getPassword()).trim();

            if (name.isEmpty() || email.isEmpty() || pass.isEmpty() || conf.isEmpty()) {
                signupErrLbl.setText("Please fill in all fields.");
                return;
            }
            if (!pass.equals(conf)) {
                signupErrLbl.setText("Passwords do not match.");
                return;
            }
            if (pass.length() < 6) {
                signupErrLbl.setText("Password must be at least 6 characters.");
                return;
            }
            if(!email.matches("[\\w.-]+@[\\w.-]+\\.[a-zA-Z]{2,}$")){
                signupErrLbl.setText("Email is invalid");
                return;
            }

            btnSignUp.setEnabled(false);
            btnSignUp.setText("Creating account…");
            new Thread(() -> {
                try {
                    AuthUser user = auth.signUp(name, email, pass);
                    auth.insertProfile(user);  // register profile for name-based group linking
                    SwingUtilities.invokeLater(() -> openMainFrame(user));
                } catch (AuthException ex) {
                    String msg = ex.getMessage();
                    boolean isInfo = msg != null && msg.contains("confirm your email");
                    SwingUtilities.invokeLater(() -> {
                        if (isInfo) {
                            signupErrLbl.setForeground(SUCCESS);
                        } else {
                            signupErrLbl.setForeground(DANGER);
                        }
                        signupErrLbl.setText("<html><body style='width:300px'>" + msg + "</body></html>");
                        btnSignUp.setEnabled(true);
                        btnSignUp.setText("Create Account");
                    });
                } catch (Exception ex) {
                    ex.printStackTrace();
                    SwingUtilities.invokeLater(() -> {
                        signupErrLbl.setForeground(DANGER);
                        signupErrLbl.setText("Error: " + ex.getMessage());
                        btnSignUp.setEnabled(true);
                        btnSignUp.setText("Create Account");
                    });
                }
            }).start();
        };

        btnSignUp.addActionListener(e -> doSignUp.run());
        tfName.addActionListener(e -> tfEmail.requestFocus());
        tfEmail.addActionListener(e -> tfPassword.requestFocus());
        tfPassword.addActionListener(e -> tfConfirm.requestFocus());
        tfConfirm.addActionListener(e -> doSignUp.run());
        goLogin.addActionListener(e -> {
            signupErrLbl.setText("");
            cardLayout.show(cardPanel, CARD_LOGIN);
            setTitle("SplitEase — Sign In");
        });

        outer.add(card);
        return outer;
    }

    // ════════════════════════════════════════════════════════
    //  TRANSITION
    // ════════════════════════════════════════════════════════
    private void openMainFrame(AuthUser user) {
        dispose();
        new MainFrame(user, auth.getAccessToken());
    }

    // ════════════════════════════════════════════════════════
    //  COMPONENT HELPERS
    // ════════════════════════════════════════════════════════
    private JPanel card() {
        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setBackground(BG_CARD);
        p.setPreferredSize(new Dimension(480, 380));
        p.setMaximumSize(new Dimension(480, Integer.MAX_VALUE));
        return p;
    }

    private JPanel fieldRow(String labelText, JComponent field) {
        JPanel row = new JPanel();
        row.setLayout(new BoxLayout(row, BoxLayout.Y_AXIS));
        row.setOpaque(false);
        row.setAlignmentX(Component.CENTER_ALIGNMENT);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 60));

        JLabel lbl = label(labelText, FONT_SMALL, TEXT_SEC);
        lbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        lbl.setBorder(new EmptyBorder(0, 0, 4, 0));

        field.setAlignmentX(Component.LEFT_ALIGNMENT);
        field.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));

        row.add(lbl);
        row.add(field);
        return row;
    }

    private JTextField inputField(String placeholder) {
        JTextField tf = new JTextField();
        tf.setFont(FONT_NORM);
        tf.setBackground(BG_INPUT);
        tf.setForeground(TEXT_PRI);
        tf.setCaretColor(TEXT_PRI);
        styleInput(tf);
        return tf;
    }

    private JPasswordField passwordField(String placeholder) {
        JPasswordField tf = new JPasswordField();
        tf.setFont(FONT_NORM);
        tf.setBackground(BG_INPUT);
        tf.setForeground(TEXT_PRI);
        tf.setCaretColor(TEXT_PRI);
        styleInput(tf);
        return tf;
    }

    private void styleInput(JComponent tf) {
        LineBorder normal = new LineBorder(BORDER_COL, 1, true);
        LineBorder focused = new LineBorder(ACCENT, 2, true);
        tf.setBorder(new CompoundBorder(normal, new EmptyBorder(6, 10, 6, 10)));
        tf.addFocusListener(new FocusAdapter() {
            public void focusGained(FocusEvent e) {
                tf.setBorder(new CompoundBorder(focused, new EmptyBorder(6, 10, 6, 10)));
            }
            public void focusLost(FocusEvent e) {
                tf.setBorder(new CompoundBorder(normal, new EmptyBorder(6, 10, 6, 10)));
            }
        });
    }

    private JButton accentButton(String text) {
        JButton btn = new JButton(text) {
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                boolean pressed = getModel().isPressed();
                boolean hover   = getModel().isRollover();
                Color bg = pressed ? ACCENT_DK : hover ? ACCENT_DK : ACCENT;
                g2.setColor(bg);
                g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 8, 8));
                g2.dispose();
                super.paintComponent(g);
            }
        };
        btn.setFont(new Font("SansSerif", Font.BOLD, 13));
        btn.setForeground(Color.WHITE);
        btn.setOpaque(false);
        btn.setContentAreaFilled(false);
        btn.setBorderPainted(false);
        btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setBorder(new EmptyBorder(10, 20, 10, 20));
        return btn;
    }

    private JButton linkButton(String text) {
        JButton btn = new JButton(text);
        btn.setFont(new Font("SansSerif", Font.BOLD, 11));
        btn.setForeground(ACCENT);
        btn.setOpaque(false);
        btn.setContentAreaFilled(false);
        btn.setBorderPainted(false);
        btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setBorder(BorderFactory.createEmptyBorder());
        return btn;
    }

    private JLabel label(String text, Font font, Color color) {
        JLabel l = new JLabel(text);
        l.setFont(font);
        l.setForeground(color);
        return l;
    }

    // ════════════════════════════════════════════════════════
    //  ENTRY POINT (now lives here instead of MainFrame)
    // ════════════════════════════════════════════════════════
    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {}
        SwingUtilities.invokeLater(AuthFrame::new);
    }
}
