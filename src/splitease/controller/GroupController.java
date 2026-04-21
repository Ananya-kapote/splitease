package splitease.controller;

import splitease.auth.AuthUser;
import splitease.exception.DuplicateGroupException;
import splitease.exception.InsufficientMembersException;
import splitease.exception.InvalidExpenseException;
import splitease.model.*;

import java.util.ArrayList;
import java.util.List;

/**
 * Manages groups and expenses for the currently logged-in user.
 * All data is persisted to (and loaded from) Supabase via SupabaseClient.
 */
public class GroupController {

    private final AuthUser user;
    private final SupabaseClient db;
    private List<Group> groups = new ArrayList<>();

    public GroupController(AuthUser user, String accessToken) {
        this.user = user;
        this.db   = new SupabaseClient(user, accessToken);
        loadFromSupabase();
    }

    /** Refreshes all group data from Supabase. */
    public void loadFromSupabase() {
        // First link any unlinked member rows that match this user's display name
        db.linkCurrentUser();
        groups = db.fetchGroups();
    }

    // ── Group CRUD ───────────────────────────────────────────

    public Group createGroup(String name, List<String> members, String color)
            throws DuplicateGroupException, InsufficientMembersException {
        if (name == null || name.isBlank())
            throw new IllegalArgumentException("Group name cannot be empty.");
        for (Group g : groups) {
            if (g.getName().equalsIgnoreCase(name))
                throw new DuplicateGroupException(name);
        }
        if (members == null || members.size() < 2)
            throw new InsufficientMembersException();

        try {
            String id = db.createGroup(name, members, color);
            Group g   = new Group(id, name, members, color);
            groups.add(g);
            return g;
        } catch (Exception e) {
            throw new IllegalArgumentException("Could not save group: " + e.getMessage());
        }
    }

    // ── Expense CRUD ─────────────────────────────────────────

    public void addExpense(Group group, String desc, double amount,
                           String paidBy, List<String> members, String category)
            throws InvalidExpenseException {
        if (amount <= 0)
            throw new InvalidExpenseException("Amount must be greater than zero.");
        if (members == null || members.isEmpty())
            throw new InvalidExpenseException("Select at least one member.");

        // Add locally first so the UI updates immediately
        SplitStrategy strategy = new EqualSplit();
        group.addExpense(new Expense(desc, amount, paidBy, strategy, members, category));

        // Then persist to Supabase in the background
        try {
            db.createExpense(group.getSupabaseId(), desc, amount, paidBy, members, category);
        } catch (Exception e) {
            System.err.println("[GroupController] Supabase save warning: " + e.getMessage());
        }
    }

    // ── Settlement ───────────────────────────────────────────

    public void settle(Group group, String from, String to, double amount) {
        // Save to local model first
        group.settle(from, to, amount);

        // Then persist to Supabase
        try {
            System.out.println("[GroupController] Settling: " + from + " → " + to + " ₹" + amount
                    + " in group " + group.getSupabaseId());
            db.recordSettlement(group.getSupabaseId(), from, to, amount);
            System.out.println("[GroupController] Settlement saved to Supabase successfully.");
        } catch (Exception e) {
            System.err.println("[GroupController] settle error: " + e.getMessage());
            e.printStackTrace();
        }
    }

    // ── Delete ───────────────────────────────────────────────

    public void deleteGroup(Group group) {
        try {
            db.deleteGroup(group.getSupabaseId());
        } catch (Exception e) {
            System.err.println("[GroupController] deleteGroup error: " + e.getMessage());
            throw new IllegalArgumentException("Could not delete group: " + e.getMessage());
        }
        groups.remove(group);
    }

    // ── Getters ──────────────────────────────────────────────

    public List<Group> getGroups() { return groups; }
    public AuthUser    getUser()   { return user; }
}
