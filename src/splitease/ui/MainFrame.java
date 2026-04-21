package splitease.ui;

import splitease.auth.AuthUser;
import splitease.controller.GroupController;
import splitease.exception.DuplicateGroupException;
import splitease.exception.InsufficientMembersException;
import splitease.exception.InvalidExpenseException;
import splitease.model.DebtTransaction;
import splitease.model.Group;

import javax.swing.*;
import javax.swing.border.*;
import java.awt.*;
import java.awt.event.*;
import java.util.ArrayList;
import java.util.List;


public class MainFrame extends JFrame {

    // ── Colors ──────────────────────────────────────────────
    private static final Color BG_DARK    = new Color(219, 234, 254);
    private static final Color BG_CARD    = new Color(239, 246, 255);
    private static final Color BG_HOVER   = new Color(191, 219, 254);
    private static final Color BG_INPUT   = new Color(255, 255, 255);
    private static final Color ACCENT     = new Color(37, 99, 235);
    private static final Color DANGER     = new Color(220, 38, 38);
    private static final Color TEXT_PRI   = new Color(15, 23, 42);
    private static final Color TEXT_SEC   = new Color(71, 85, 105);
    private static final Color TEXT_HINT  = new Color(148, 163, 184);
    private static final Color BORDER_COL = new Color(186, 230, 253);

    private static final Font FONT_BIG    = new Font("SansSerif", Font.BOLD,   20);
    private static final Font FONT_MED    = new Font("SansSerif", Font.BOLD,   14);
    private static final Font FONT_NORM   = new Font("SansSerif", Font.PLAIN,  13);
    private static final Font FONT_SMALL  = new Font("SansSerif", Font.PLAIN,  11);
    private static final Font FONT_TITLE  = new Font("SansSerif", Font.BOLD,   16);

    // ── State ──────────────────────────────────────────
    private final GroupController controller;
    private final AuthUser currentUser;
    private Group currentGroup;

    // ── Panels ───────────────────────────────────────────────
    private JPanel sidebarGroupList;
    private JLabel lblGroupName, lblGroupMeta;
    private JPanel statsPanel, expenseListPanel;
    private JScrollPane mainScroll;

    public MainFrame(AuthUser user, String accessToken) {
        this.currentUser = user;
        this.controller  = new GroupController(user, accessToken);

        setTitle("SplitEase — " + user.getDisplayName());
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(980, 650);
        setMinimumSize(new Dimension(820, 560));
        setLocationRelativeTo(null);
        getContentPane().setBackground(BG_DARK);
        setLayout(new BorderLayout());

        add(buildSidebar(), BorderLayout.WEST);
        add(buildMainArea(), BorderLayout.CENTER);

        setVisible(true);

        // Load groups off the EDT so the UI doesn't freeze if Supabase is slow
        new Thread(() -> {
            List<Group> groups = controller.getGroups();
            SwingUtilities.invokeLater(() -> {
                if (!groups.isEmpty()) {
                    currentGroup = groups.get(0);
                }
                refreshAll();
            });
        }).start();
    }

    // ════════════════════════════════════════════════════════
    //  SIDEBAR
    // ════════════════════════════════════════════════════════
    private JPanel buildSidebar() {
        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.setBackground(BG_CARD);
        sidebar.setPreferredSize(new Dimension(220, 0));
        sidebar.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, BORDER_COL));

        // header
        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(BG_CARD);
        header.setBorder(new EmptyBorder(20, 16, 14, 16));
        JLabel appName = styledLabel("SplitEase", FONT_TITLE, TEXT_PRI);
        JLabel appSub  = styledLabel("group expense tracker", FONT_SMALL, TEXT_HINT);
        JPanel hv = new JPanel(); hv.setLayout(new BoxLayout(hv, BoxLayout.Y_AXIS));
        hv.setOpaque(false); hv.add(appName); hv.add(Box.createVerticalStrut(2)); hv.add(appSub);
        header.add(hv, BorderLayout.CENTER);
        sidebar.add(header, BorderLayout.NORTH);

        // group list
        sidebarGroupList = new JPanel();
        sidebarGroupList.setLayout(new BoxLayout(sidebarGroupList, BoxLayout.Y_AXIS));
        sidebarGroupList.setBackground(BG_CARD);
        sidebarGroupList.setBorder(new EmptyBorder(4, 8, 4, 8));

        JScrollPane scroll = new JScrollPane(sidebarGroupList);
        scroll.setBorder(null);
        scroll.getViewport().setBackground(BG_CARD);
        sidebar.add(scroll, BorderLayout.CENTER);

        // new group button
        JButton btnNew = roundButton("+ new group", BG_CARD, TEXT_HINT, BORDER_COL);
        btnNew.setFont(FONT_SMALL);
        btnNew.setBorder(new CompoundBorder(
            new MatteBorder(1, 0, 0, 0, BORDER_COL),
            new EmptyBorder(12, 16, 12, 16)
        ));
        btnNew.addActionListener(e -> showNewGroupDialog());
        sidebar.add(btnNew, BorderLayout.SOUTH);

        return sidebar;
    }

    private void refreshSidebar() {
        sidebarGroupList.removeAll();
        JLabel lbl = styledLabel("GROUPS", FONT_SMALL, TEXT_HINT);
        lbl.setBorder(new EmptyBorder(8, 8, 4, 0));
        sidebarGroupList.add(lbl);

        for (Group g : controller.getGroups()) {
            boolean active = g == currentGroup;
            JPanel item = new JPanel(new BorderLayout(8, 0));
            item.setBackground(active ? BG_HOVER : BG_CARD);
            item.setBorder(new EmptyBorder(9, 10, 9, 10));
            item.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
            item.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

            // colored dot
            JPanel dot = new JPanel() {
                protected void paintComponent(Graphics g2) {
                    super.paintComponent(g2);
                    Graphics2D g2d = (Graphics2D) g2;
                    g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2d.setColor(Color.decode(g.getColorHex()));
                    g2d.fillOval(0, 4, 8, 8);
                }
            };
            dot.setOpaque(false);
            dot.setPreferredSize(new Dimension(10, 16));

            JLabel name = styledLabel(g.getName(), FONT_NORM,
                active ? TEXT_PRI : TEXT_SEC);
            if (active) name.setFont(new Font("SansSerif", Font.BOLD, 13));

            // unsettled badge
            int unsettled = g.getSimplifiedDebts().size();
            if (unsettled > 0) {
                JLabel badge = new JLabel(String.valueOf(unsettled));
                badge.setFont(FONT_SMALL);
                badge.setForeground(DANGER);
                badge.setOpaque(true);
                badge.setBackground(new Color(254, 202, 202));
                badge.setBorder(new EmptyBorder(1, 5, 1, 5));
                item.add(badge, BorderLayout.EAST);
            }

            item.add(dot, BorderLayout.WEST);
            item.add(name, BorderLayout.CENTER);

            item.addMouseListener(new MouseAdapter() {
                public void mouseClicked(MouseEvent e) {
                    currentGroup = g;
                    refreshAll();
                }
                public void mouseEntered(MouseEvent e) {
                    if (g != currentGroup) item.setBackground(new Color(147, 197, 253));
                }
                public void mouseExited(MouseEvent e) {
                    item.setBackground(g == currentGroup ? BG_HOVER : BG_CARD);
                }
            });

            sidebarGroupList.add(item);
            sidebarGroupList.add(Box.createVerticalStrut(2));
        }
        sidebarGroupList.revalidate();
        sidebarGroupList.repaint();
    }

    // ════════════════════════════════════════════════════════
    //  MAIN AREA
    // ════════════════════════════════════════════════════════
    private JPanel buildMainArea() {
        JPanel main = new JPanel(new BorderLayout());
        main.setBackground(BG_DARK);
        main.add(buildTopBar(), BorderLayout.NORTH);

        JPanel content = new JPanel();
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setBackground(BG_DARK);
        content.setBorder(new EmptyBorder(20, 24, 20, 24));

        statsPanel = new JPanel(new GridLayout(1, 3, 12, 0));
        statsPanel.setBackground(BG_DARK);
        statsPanel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 100));
        content.add(statsPanel);
        content.add(Box.createVerticalStrut(20));

        JLabel expLbl = styledLabel("Expenses", FONT_MED, TEXT_SEC);
        expLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        content.add(expLbl);
        content.add(Box.createVerticalStrut(10));

        expenseListPanel = new JPanel();
        expenseListPanel.setLayout(new BoxLayout(expenseListPanel, BoxLayout.Y_AXIS));
        expenseListPanel.setBackground(BG_DARK);
        expenseListPanel.setAlignmentX(Component.LEFT_ALIGNMENT);
        content.add(expenseListPanel);

        mainScroll = new JScrollPane(content);
        mainScroll.setBorder(null);
        mainScroll.getViewport().setBackground(BG_DARK);
        mainScroll.getVerticalScrollBar().setUnitIncrement(12);
        main.add(mainScroll, BorderLayout.CENTER);
        return main;
    }

    private JPanel buildTopBar() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBackground(BG_CARD);
        bar.setBorder(new CompoundBorder(
            new MatteBorder(0, 0, 1, 0, BORDER_COL),
            new EmptyBorder(14, 20, 14, 20)
        ));

        JPanel left = new JPanel(); left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        left.setOpaque(false);
        lblGroupName = styledLabel("—", FONT_TITLE, TEXT_PRI);
        lblGroupMeta = styledLabel("—", FONT_SMALL, TEXT_HINT);
        left.add(lblGroupName); left.add(Box.createVerticalStrut(2)); left.add(lblGroupMeta);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        right.setOpaque(false);

        // User info chip
        JPanel userChip = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        userChip.setOpaque(true);
        userChip.setBackground(BG_HOVER);
        userChip.setBorder(new CompoundBorder(
            new LineBorder(BORDER_COL, 1, true),
            new EmptyBorder(4, 10, 4, 10)
        ));
        JLabel userAvatar = new JLabel(currentUser.getDisplayName().substring(0, 1).toUpperCase()) {
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(ACCENT);
                g2.fillOval(0, 0, getWidth(), getHeight());
                g2.dispose();
                super.paintComponent(g);
            }
        };
        userAvatar.setFont(new Font("SansSerif", Font.BOLD, 10));
        userAvatar.setForeground(Color.WHITE);
        userAvatar.setHorizontalAlignment(SwingConstants.CENTER);
        userAvatar.setVerticalAlignment(SwingConstants.CENTER);
        userAvatar.setPreferredSize(new Dimension(22, 22));
        JLabel userName = styledLabel(currentUser.getDisplayName(), FONT_SMALL, TEXT_PRI);
        userChip.add(userAvatar);
        userChip.add(userName);

        JButton btnDebts = roundButton("View Debts", BG_HOVER, TEXT_SEC, BORDER_COL);
        btnDebts.addActionListener(e -> showDebtsDialog());

        JButton btnDelete = roundButton("Delete Group", BG_CARD, DANGER, new Color(254, 202, 202));
        btnDelete.setFont(FONT_SMALL);
        btnDelete.addActionListener(e -> deleteCurrentGroup());

        JButton btnAdd = roundButton("+ Add Expense", ACCENT, BG_DARK, ACCENT);
        btnAdd.setFont(new Font("SansSerif", Font.BOLD, 13));
        btnAdd.addActionListener(e -> showAddExpenseDialog());

        JButton btnSignOut = roundButton("Sign Out", BG_CARD, DANGER, new Color(254, 202, 202));
        btnSignOut.setFont(FONT_SMALL);
        btnSignOut.addActionListener(e -> signOut());

        right.add(userChip);
        right.add(btnDebts);
        right.add(btnDelete);
        right.add(btnAdd);
        right.add(btnSignOut);

        bar.add(left, BorderLayout.WEST);
        bar.add(right, BorderLayout.EAST);
        return bar;
    }

    // ════════════════════════════════════════════════════════
    //  REFRESH
    // ════════════════════════════════════════════════════════
    private void refreshAll() {
        refreshSidebar();
        if (currentGroup == null) {
            lblGroupName.setText("No groups yet");
            lblGroupMeta.setText("Create a group to get started");
            statsPanel.removeAll();
            expenseListPanel.removeAll();
            JLabel empty = styledLabel("Create your first group using the button below!", FONT_NORM, TEXT_HINT);
            empty.setAlignmentX(Component.LEFT_ALIGNMENT);
            empty.setBorder(new EmptyBorder(40, 0, 0, 0));
            expenseListPanel.add(empty);
            statsPanel.revalidate(); statsPanel.repaint();
            expenseListPanel.revalidate(); expenseListPanel.repaint();
            return;
        }
        refreshStats();
        refreshExpenses();
        lblGroupName.setText(currentGroup.getName());
        lblGroupMeta.setText(currentGroup.getMembers().size() + " members  ·  "
            + currentGroup.getExpenses().size() + " expenses");
    }

    private void refreshStats() {
        statsPanel.removeAll();
        if (currentGroup == null) { statsPanel.revalidate(); statsPanel.repaint(); return; }

        String me = currentUser.getDisplayName();
        double myShare = 0; // my per-person portion from real expenses

        for (var e : currentGroup.getExpenses()) {
            boolean iMember = e.getMembers().stream().anyMatch(m -> m.equalsIgnoreCase(me));
            if (iMember) myShare += e.getSharePerPerson();
        }

        // Net balance: positive = owed to me, negative = I owe someone
        double netBalance = currentGroup.getBalances().getOrDefault(me, 0.0);

        double total    = currentGroup.getTotalSpent();
        int    expCount = currentGroup.getExpenses().size();

        boolean iAmOwed = netBalance > 0.01;
        boolean iOwe    = netBalance < -0.01;

        statsPanel.add(statCard("Total Spent",
            "₹" + String.format("%,.0f", total),
            expCount + " expense" + (expCount == 1 ? "" : "s"), TEXT_PRI));
        statsPanel.add(statCard("Your Share",
            "₹" + String.format("%,.0f", myShare),
            "per person", TEXT_PRI));
        statsPanel.add(statCard(
            iAmOwed ? "You Are Owed" : iOwe ? "You Owe" : "All Settled",
            "₹" + String.format("%,.0f", Math.abs(netBalance)),
            iAmOwed ? "from others" : iOwe ? "to someone" : "great job!",
            iAmOwed ? ACCENT : iOwe ? DANGER : TEXT_HINT));
        statsPanel.revalidate(); statsPanel.repaint();
    }

    private void refreshExpenses() {
        expenseListPanel.removeAll();
        var expenses = currentGroup.getExpenses();
        if (expenses.isEmpty()) {
            JLabel empty = styledLabel("No expenses yet — add one!", FONT_NORM, TEXT_HINT);
            empty.setAlignmentX(Component.LEFT_ALIGNMENT);
            empty.setBorder(new EmptyBorder(20, 0, 0, 0));
            expenseListPanel.add(empty);
        } else {
            for (var exp : expenses) {
                expenseListPanel.add(expenseRow(exp));
                expenseListPanel.add(Box.createVerticalStrut(6));
            }
        }
        expenseListPanel.revalidate(); expenseListPanel.repaint();
        SwingUtilities.invokeLater(() -> mainScroll.getVerticalScrollBar().setValue(0));
    }

    // ════════════════════════════════════════════════════════
    //  COMPONENTS
    // ════════════════════════════════════════════════════════
    private JPanel statCard(String label, String value, String sub, Color valueColor) {
        JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBackground(BG_CARD);
        card.setBorder(new CompoundBorder(
            new LineBorder(BORDER_COL, 1, true),
            new EmptyBorder(14, 16, 14, 16)
        ));
        card.add(styledLabel(label, FONT_SMALL, TEXT_HINT));
        card.add(Box.createVerticalStrut(6));
        card.add(styledLabel(value, FONT_BIG, valueColor));
        card.add(Box.createVerticalStrut(3));
        card.add(styledLabel(sub, FONT_SMALL, TEXT_HINT));
        return card;
    }

    private JPanel expenseRow(splitease.model.Expense exp) {
        JPanel row = new JPanel(new BorderLayout(12, 0));
        row.setBackground(BG_CARD);
        row.setBorder(new CompoundBorder(
            new LineBorder(BORDER_COL, 1, true),
            new EmptyBorder(11, 14, 11, 14)
        ));
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 60));

        // category icon pill
        JLabel icon = new JLabel(catEmoji(exp.getCategory()));
        icon.setFont(new Font("SansSerif", Font.PLAIN, 16));
        icon.setOpaque(true);
        icon.setBackground(BG_HOVER);
        icon.setBorder(new EmptyBorder(6, 8, 6, 8));
        icon.setHorizontalAlignment(SwingConstants.CENTER);
        icon.setPreferredSize(new Dimension(40, 40));

        // info
        JPanel info = new JPanel(); info.setLayout(new BoxLayout(info, BoxLayout.Y_AXIS));
        info.setOpaque(false);
        JPanel nameRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        nameRow.setOpaque(false);
        nameRow.add(styledLabel(exp.getDescription(), FONT_MED, TEXT_PRI));
        JLabel tag = styledLabel(" " + exp.getSplitType() + " ", FONT_SMALL, ACCENT);
        tag.setOpaque(true); tag.setBackground(new Color(219, 234, 254));
        tag.setBorder(new EmptyBorder(2, 4, 2, 4));
        nameRow.add(tag);
        info.add(nameRow);
        info.add(styledLabel("Paid by " + exp.getPaidBy() + "  ·  " + exp.getMembers().size() + " people", FONT_SMALL, TEXT_HINT));

        // amount
        JPanel amtPanel = new JPanel(); amtPanel.setLayout(new BoxLayout(amtPanel, BoxLayout.Y_AXIS));
        amtPanel.setOpaque(false);
        JLabel total = styledLabel("₹" + String.format("%,.0f", exp.getAmount()), FONT_MED, TEXT_PRI);
        total.setHorizontalAlignment(SwingConstants.RIGHT);
        JLabel per = styledLabel("₹" + String.format("%,.0f", exp.getSharePerPerson()) + "/person", FONT_SMALL, TEXT_HINT);
        per.setHorizontalAlignment(SwingConstants.RIGHT);
        amtPanel.add(total); amtPanel.add(Box.createVerticalStrut(2)); amtPanel.add(per);

        row.add(icon, BorderLayout.WEST);
        row.add(info, BorderLayout.CENTER);
        row.add(amtPanel, BorderLayout.EAST);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        return row;
    }

    // ════════════════════════════════════════════════════════
    //  DIALOGS
    // ════════════════════════════════════════════════════════
    private void showAddExpenseDialog() {
        JDialog dialog = styledDialog("Add Expense", 420, 420);

        JPanel form = new JPanel();
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        form.setBackground(BG_CARD);
        form.setBorder(new EmptyBorder(20, 20, 20, 20));

        JTextField tfDesc   = styledField("e.g. Hotel booking");
        JTextField tfAmount = styledField("0");
        String[] memberArr  = currentGroup.getMembers().toArray(new String[0]);
        JComboBox<String> cbPaidBy = styledCombo(memberArr);
        String[] categories = {"Stay", "Food", "Travel", "Fun", "Utility", "Other"};
        JComboBox<String> cbCat = styledCombo(categories);

        // member checkboxes
        List<JCheckBox> memberBoxes = new ArrayList<>();
        JPanel memberPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        memberPanel.setBackground(BG_INPUT);
        memberPanel.setBorder(new LineBorder(BORDER_COL, 1, true));
        for (String m : currentGroup.getMembers()) {
            JCheckBox cb = new JCheckBox(m, true);
            cb.setBackground(BG_INPUT);
            cb.setForeground(TEXT_PRI);
            cb.setFont(FONT_NORM);
            memberBoxes.add(cb);
            memberPanel.add(cb);
        }

        
        form.add(formRow("Amount (₹)", tfAmount));
        form.add(Box.createVerticalStrut(12));
        form.add(formRow("Paid By", cbPaidBy));
        form.add(Box.createVerticalStrut(12));
        form.add(formRow("Category", cbCat));
        form.add(Box.createVerticalStrut(12));
        form.add(formRow("Description (Optional)", tfDesc));
        form.add(Box.createVerticalStrut(12));

        JLabel splitLbl = styledLabel("Split Between", FONT_SMALL, TEXT_SEC);
        splitLbl.setAlignmentX(Component.CENTER_ALIGNMENT);
        form.add(splitLbl);
        form.add(Box.createVerticalStrut(4));
        memberPanel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 70));
        form.add(memberPanel);
        JLabel errLbl = styledLabel("", FONT_SMALL, DANGER);
        form.add(Box.createVerticalStrut(8));
        form.add(errLbl);

        // buttons
        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        btns.setBackground(BG_CARD);
        JButton cancel = roundButton("Cancel", BG_HOVER, TEXT_SEC, BORDER_COL);
        JButton add    = roundButton("Add Expense", ACCENT, BG_DARK, ACCENT);
        add.setFont(new Font("SansSerif", Font.BOLD, 13));
        cancel.addActionListener(e -> dialog.dispose());
        add.addActionListener(e -> {
            try {
                String desc = tfDesc.getText().trim();
                double amt  = Double.parseDouble(tfAmount.getText().trim());
                String paid = (String) cbPaidBy.getSelectedItem();
                String cat  = (String) cbCat.getSelectedItem();
                List<String> selected = new ArrayList<>();
                for (JCheckBox cb : memberBoxes) if (cb.isSelected()) selected.add(cb.getText());
                controller.addExpense(currentGroup, desc, amt, paid, selected, cat);
                dialog.dispose();
                refreshAll();
            } catch (NumberFormatException ex) {
                errLbl.setText("Enter a valid number for amount.");
            } catch (InvalidExpenseException ex) {
                errLbl.setText(ex.getMessage());
            }
        });
        btns.add(cancel); btns.add(add);

        dialog.add(form, BorderLayout.CENTER);
        dialog.add(btns, BorderLayout.SOUTH);
        dialog.getRootPane().setDefaultButton(add);
        dialog.setVisible(true);
    }

    private void showDebtsDialog() {
        List<DebtTransaction> debts = currentGroup.getSimplifiedDebts();
        JDialog dialog = styledDialog("Simplified Debts — " + currentGroup.getName(), 420,
            debts.isEmpty() ? 180 : 140 + debts.size() * 52);

        JPanel content = new JPanel();
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setBackground(BG_CARD);
        content.setBorder(new EmptyBorder(16, 20, 16, 20));

        JLabel sub = styledLabel("Minimum transactions to settle all balances", FONT_SMALL, TEXT_HINT);
        sub.setAlignmentX(Component.LEFT_ALIGNMENT);
        content.add(sub);
        content.add(Box.createVerticalStrut(14));

        if (debts.isEmpty()) {
            JLabel ok = styledLabel("All settled up!", FONT_MED, ACCENT);
            ok.setAlignmentX(Component.LEFT_ALIGNMENT);
            content.add(ok);
        } else {
            for (DebtTransaction dt : debts) {
                JPanel row = new JPanel(new BorderLayout(8, 0));
                row.setBackground(BG_HOVER);
                row.setBorder(new CompoundBorder(
                    new LineBorder(BORDER_COL, 1, true),
                    new EmptyBorder(10, 14, 10, 14)
                ));
                row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 46));

                JLabel fromLbl = avatar(dt.getFrom());
                JLabel arrow   = styledLabel("  owes  ", FONT_SMALL, TEXT_HINT);
                JLabel toLbl   = avatar(dt.getTo());
                JLabel amtLbl  = styledLabel("₹" + String.format("%.0f", dt.getAmount()), FONT_MED, DANGER);
                amtLbl.setHorizontalAlignment(SwingConstants.RIGHT);

                JButton settleBtn = roundButton("Settle", BG_CARD, ACCENT, ACCENT);
                settleBtn.setFont(FONT_SMALL);
                settleBtn.addActionListener(e -> {
                controller.settle(currentGroup, dt.getFrom(), dt.getTo(), dt.getAmount());
                dialog.dispose();
                refreshAll(); });

                JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
                left.setOpaque(false);
                left.add(fromLbl); left.add(arrow); left.add(toLbl);

                row.add(left, BorderLayout.WEST);
                row.add(amtLbl, BorderLayout.CENTER);
                row.add(settleBtn, BorderLayout.EAST);
                row.setAlignmentX(Component.LEFT_ALIGNMENT);
                content.add(row);
                content.add(Box.createVerticalStrut(6));
            }
        }

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        btns.setBackground(BG_CARD);
        JButton close = roundButton("Close", BG_HOVER, TEXT_SEC, BORDER_COL);
        close.addActionListener(e -> dialog.dispose());
        btns.add(close);

        dialog.add(content, BorderLayout.CENTER);
        dialog.add(btns, BorderLayout.SOUTH);
        dialog.setVisible(true);
    }

    private void showNewGroupDialog() {
        JDialog dialog = styledDialog("Create New Group", 420, 400);

        JPanel form = new JPanel();
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        form.setBackground(BG_CARD);
        form.setBorder(new EmptyBorder(20, 20, 20, 20));

        JTextField tfName = styledField("e.g. Ladakh Trip");
        String[] colorNames = {"Teal (#1D9E75)", "Blue (#378ADD)", "Coral (#D85A30)",
                               "Pink (#D4537E)", "Amber (#BA7517)", "Purple (#534AB7)"};
        String[] colorHexes = {"#1D9E75", "#378ADD", "#D85A30", "#D4537E", "#BA7517", "#534AB7"};
        JComboBox<String> cbColor = styledCombo(colorNames);

        // member input area — current user is always included (non-removable)
        List<String> addedMembers = new ArrayList<>();
        addedMembers.add(currentUser.getDisplayName());

        JTextField tfMember = styledField("Type name and press Add");
        JPanel tagsPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 4));
        tagsPanel.setBackground(BG_INPUT);
        tagsPanel.setBorder(new LineBorder(BORDER_COL, 1, true));
        tagsPanel.setMinimumSize(new Dimension(0, 48));

        // Pre-populate the current user as a locked (non-removable) tag
        JPanel selfTag = new JPanel(new FlowLayout(FlowLayout.LEFT, 3, 0));
        selfTag.setBackground(new Color(187, 222, 251));
        selfTag.setBorder(BorderFactory.createLineBorder(ACCENT, 1));
        JLabel selfLbl = styledLabel(currentUser.getDisplayName() + " (You)", FONT_SMALL, ACCENT);
        selfTag.add(selfLbl);
        tagsPanel.add(selfTag);

        JButton addBtn = roundButton("Add", BG_HOVER, ACCENT, ACCENT);
        addBtn.setFont(FONT_SMALL);

        Runnable addMember = () -> {
            String name = tfMember.getText().trim();
            if (!name.isEmpty() && !addedMembers.contains(name)
                    && !name.equalsIgnoreCase(currentUser.getDisplayName())) {
                addedMembers.add(name);
                JPanel tag = new JPanel(new FlowLayout(FlowLayout.LEFT, 3, 0));
                tag.setBackground(new Color(219, 234, 254));
                tag.setBorder(BorderFactory.createLineBorder(ACCENT, 1));
                JLabel nameLbl = styledLabel(name, FONT_SMALL, ACCENT);
                JButton removeBtn = new JButton("×");
                removeBtn.setFont(FONT_SMALL);
                removeBtn.setForeground(TEXT_HINT);
                removeBtn.setBackground(new Color(219, 234, 254));
                removeBtn.setBorder(new EmptyBorder(0, 3, 0, 0));
                removeBtn.setContentAreaFilled(false);
                removeBtn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                removeBtn.addActionListener(ev -> {
                    addedMembers.remove(name);
                    tagsPanel.remove(tag);
                    tagsPanel.revalidate(); tagsPanel.repaint();
                });
                tag.add(nameLbl); tag.add(removeBtn);
                tagsPanel.add(tag);
                tagsPanel.revalidate(); tagsPanel.repaint();
                tfMember.setText("");
            }
        };

        addBtn.addActionListener(e -> addMember.run());
        tfMember.addActionListener(e -> addMember.run());

        JPanel memberInputRow = new JPanel(new BorderLayout(6, 0));
        memberInputRow.setOpaque(false);
        memberInputRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
        memberInputRow.add(tfMember, BorderLayout.CENTER);
        memberInputRow.add(addBtn, BorderLayout.EAST);

        JLabel errLbl = styledLabel("", FONT_SMALL, DANGER);

        form.add(formRow("Group Name", tfName));
        form.add(Box.createVerticalStrut(12));
        form.add(formRow("Color", cbColor));
        form.add(Box.createVerticalStrut(12));
        form.add(styledLabel("Add Members", FONT_SMALL, TEXT_SEC));
        form.add(Box.createVerticalStrut(4));
        form.add(memberInputRow);
        form.add(Box.createVerticalStrut(6));
        tagsPanel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 80));
        form.add(tagsPanel);
        form.add(Box.createVerticalStrut(8));
        form.add(errLbl);

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        btns.setBackground(BG_CARD);
        JButton cancel = roundButton("Cancel", BG_HOVER, TEXT_SEC, BORDER_COL);
        JButton create = roundButton("Create Group", ACCENT, BG_DARK, ACCENT);
        create.setFont(new Font("SansSerif", Font.BOLD, 13));
        cancel.addActionListener(e -> dialog.dispose());
        // ── Refresh in background so UI doesn't freeze ────────────
        create.addActionListener(e -> {
            try {
                String name  = tfName.getText().trim();
                String color = colorHexes[cbColor.getSelectedIndex()];
                // Add current user automatically to all new groups
                List<String> allMembers = new ArrayList<>(addedMembers);
                if (!allMembers.contains(currentUser.getDisplayName())) {
                    allMembers.add(0, currentUser.getDisplayName());
                }
                controller.createGroup(name, allMembers, color);
                currentGroup = controller.getGroups().get(controller.getGroups().size() - 1);
                dialog.dispose();
                refreshAll();
            } catch (DuplicateGroupException | InsufficientMembersException ex) {
                errLbl.setText(ex.getMessage());
            } catch (IllegalArgumentException ex) {
                errLbl.setText(ex.getMessage());
            }
        });
        btns.add(cancel); btns.add(create);

        dialog.add(form, BorderLayout.CENTER);
        dialog.add(btns, BorderLayout.SOUTH);
        dialog.setVisible(true);
    }

    // ════════════════════════════════════════════════════════
    //  HELPERS
    // ════════════════════════════════════════════════════════
    private JDialog styledDialog(String title, int w, int h) {
        JDialog d = new JDialog(this, title, true);
        d.setSize(w, h);
        d.setLocationRelativeTo(this);
        d.setLayout(new BorderLayout());
        d.getContentPane().setBackground(BG_CARD);
        d.setResizable(false);
        return d;
    }

    private JLabel styledLabel(String text, Font font, Color color) {
        JLabel l = new JLabel(text);
        l.setFont(font); l.setForeground(color);
        return l;
    }

    private JTextField styledField(String placeholder) {
    JTextField tf = new JTextField();
    tf.setFont(FONT_NORM);
    tf.setBackground(BG_INPUT);
    tf.setForeground(TEXT_PRI);
    tf.setCaretColor(TEXT_PRI);

    LineBorder normalBorder = new LineBorder(BORDER_COL, 1, true);
    LineBorder focusBorder = new LineBorder(ACCENT, 2, true);

    tf.setBorder(new CompoundBorder(
        normalBorder,
        new EmptyBorder(6, 10, 6, 10)
    ));

    tf.setMaximumSize(new Dimension(250, 36)); // 👈 keeps it centered nicely

    tf.addFocusListener(new FocusAdapter() {
        public void focusGained(FocusEvent e) {
            tf.setBorder(new CompoundBorder(
                focusBorder,
                new EmptyBorder(6, 10, 6, 10)
            ));
        }

        public void focusLost(FocusEvent e) {
            tf.setBorder(new CompoundBorder(
                normalBorder,
                new EmptyBorder(6, 10, 6, 10)
            ));
        }
    });

    return tf;
}
    private <T> JComboBox<T> styledCombo(T[] items) {
        JComboBox<T> cb = new JComboBox<>(items);
        cb.setFont(FONT_NORM);
        cb.setBackground(BG_INPUT);
        cb.setForeground(TEXT_PRI);
        cb.setMaximumSize(new Dimension(250, 36));
        cb.setAlignmentX(Component.CENTER_ALIGNMENT);
        cb.setBorder(new LineBorder(BORDER_COL, 1, true));
        return cb;
    }

    private JPanel formRow(String label, JComponent field) {
    JPanel row = new JPanel();
    row.setLayout(new BoxLayout(row, BoxLayout.Y_AXIS));
    row.setOpaque(false);
    row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 60));

    JLabel lbl = styledLabel(label, FONT_SMALL, TEXT_SEC);
    lbl.setAlignmentX(Component.CENTER_ALIGNMENT);
    lbl.setBorder(new EmptyBorder(0, 0, 4, 0));

    field.setAlignmentX(Component.CENTER_ALIGNMENT);

    row.add(lbl);
    row.add(field);

    return row;
}

    private JButton roundButton(String text, Color bg, Color fg, Color border) {
        JButton btn = new JButton(text) {
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(getModel().isPressed() ? bg.darker() :
                            getModel().isRollover() ? bg.brighter() : bg);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 8, 8);
                g2.setColor(border);
                g2.drawRoundRect(0, 0, getWidth()-1, getHeight()-1, 8, 8);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        btn.setFont(FONT_NORM);
        btn.setForeground(fg);
        btn.setOpaque(false);
        btn.setContentAreaFilled(false);
        btn.setBorderPainted(false);
        btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setBorder(new EmptyBorder(7, 16, 7, 16));
        return btn;
    }

    private JLabel avatar(String name) {
        JLabel lbl = new JLabel(name.substring(0, 1).toUpperCase()) {
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(ACCENT.darker());
                g2.fillOval(0, 0, getWidth(), getHeight());
                g2.dispose();
                super.paintComponent(g);
            }
        };
        lbl.setFont(new Font("SansSerif", Font.BOLD, 11));
        lbl.setForeground(TEXT_PRI);
        lbl.setHorizontalAlignment(SwingConstants.CENTER);
        lbl.setVerticalAlignment(SwingConstants.CENTER);
        lbl.setPreferredSize(new Dimension(26, 26));
        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setOpaque(false);
        JLabel label = styledLabel(" " + name, FONT_NORM, TEXT_PRI);
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        p.setOpaque(false);
        p.add(lbl); p.add(label);
        return lbl;
    }

    private String catEmoji(String cat) {
        return switch (cat.toLowerCase()) {
            case "stay"    -> "🏠";
            case "food"    -> "🍽";
            case "travel"  -> "🚗";
            case "fun"     -> "🎉";
            case "utility" -> "⚡";
            default        -> "📦";
        };
    }

    // ── Delete Group ─────────────────────────────────────────
    private void deleteCurrentGroup() {
        if (currentGroup == null) return;
        int choice = JOptionPane.showConfirmDialog(this,
            "Delete \"" + currentGroup.getName() + "\" and all its expenses?\nThis cannot be undone.",
            "Delete Group", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (choice == JOptionPane.YES_OPTION) {
            try {
                controller.deleteGroup(currentGroup);
                List<Group> remaining = controller.getGroups();
                currentGroup = remaining.isEmpty() ? null : remaining.get(0);
                refreshAll();
            } catch (IllegalArgumentException ex) {
                JOptionPane.showMessageDialog(this,
                    ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    // ── Sign Out ─────────────────────────────────────────────
    private void signOut() {
        int choice = JOptionPane.showConfirmDialog(this,
            "Are you sure you want to sign out?",
            "Sign Out", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
        if (choice == JOptionPane.YES_OPTION) {
            dispose();
            SwingUtilities.invokeLater(AuthFrame::new);
        }
    }
}