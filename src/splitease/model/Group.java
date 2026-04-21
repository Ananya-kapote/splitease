package splitease.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public class Group {
    private String supabaseId; // UUID from Supabase (null for purely local groups)
    private String name;
    private List<String> members;
    private List<Expense> expenses;
    private List<DebtTransaction> settlements;  // separate from expenses
    private String colorHex;

    /** Used when loading from Supabase (has a known UUID). */
    public Group(String supabaseId, String name, List<String> members, String colorHex) {
        this.supabaseId  = supabaseId;
        this.name        = name;
        this.members     = new ArrayList<>(members);
        this.expenses    = new LinkedList<>();
        this.settlements = new ArrayList<>();
        this.colorHex    = colorHex;
    }

    /** Legacy constructor (no UUID — used before saving to Supabase). */
    public Group(String name, List<String> members, String colorHex) {
        this(null, name, members, colorHex);
    }

    public void addExpense(Expense e) { expenses.add(e); }

    public void addSettlement(DebtTransaction s) { settlements.add(s); }

    public List<Expense> getExpenses() { return Collections.unmodifiableList(expenses); }

    public List<DebtTransaction> getSettlements() { return Collections.unmodifiableList(settlements); }

    /** Total spent = only real expenses, NOT settlements. */
    public double getTotalSpent() {
        double total = 0;
        for (Expense e : expenses) total += e.getAmount();
        return total;
    }

    /**
     * Calculates net balances for each member.
     * Positive = owed money (creditor), Negative = owes money (debtor).
     * Settlements reduce the balance: from loses money, to gains money.
     */
    public Map<String, Double> getBalances() {
        // TreeMap with case-insensitive keys so "bob" and "Bob" are the same person
        Map<String, Double> bal = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (String m : members) bal.put(m, 0.0);

        // Process real expenses
        for (Expense e : expenses) {
            bal.put(e.getPaidBy(),
                round(bal.getOrDefault(e.getPaidBy(), 0.0) + e.getAmount()));
            for (Map.Entry<String, Double> entry : e.getShares().entrySet()) {
                bal.put(entry.getKey(),
                    round(bal.getOrDefault(entry.getKey(), 0.0) - entry.getValue()));
            }
        }

        // Process settlements: "from" paid "to", so from's balance goes up, to's goes down
        for (DebtTransaction s : settlements) {
            bal.put(s.getFrom(),
                round(bal.getOrDefault(s.getFrom(), 0.0) + s.getAmount()));
            bal.put(s.getTo(),
                round(bal.getOrDefault(s.getTo(), 0.0) - s.getAmount()));
        }

        return bal;
    }

    private double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    public List<DebtTransaction> getSimplifiedDebts() {
        Map<String, Double> bal = getBalances();

        List<Map.Entry<String, Double>> creditors = new ArrayList<>();
        List<Map.Entry<String, Double>> debtors = new ArrayList<>();

        for (var entry : bal.entrySet()) {
            double value = entry.getValue();
            if (value > 0.01) creditors.add(Map.entry(entry.getKey(), value));
            else if (value < -0.01) debtors.add(Map.entry(entry.getKey(), -value));
        }

        List<DebtTransaction> result = new ArrayList<>();
        int i = 0, j = 0;

        while (i < creditors.size() && j < debtors.size()) {
            var cred = creditors.get(i);
            var debt = debtors.get(j);

            double amount = Math.min(cred.getValue(), debt.getValue());

            result.add(new DebtTransaction(debt.getKey(), cred.getKey(), round(amount)));

            double newCred = round(cred.getValue() - amount);
            double newDebt = round(debt.getValue() - amount);

            creditors.set(i, Map.entry(cred.getKey(), newCred));
            debtors.set(j, Map.entry(debt.getKey(), newDebt));

            if (newCred <= 0.01) i++;
            if (newDebt <= 0.01) j++;
        }

        return result;
    }

    public String getSupabaseId() { return supabaseId; }
    public void setSupabaseId(String id) { this.supabaseId = id; }
    public String getName() { return name; }
    public List<String> getMembers() { return members; }
    public String getColorHex() { return colorHex; }

    @Override
    public String toString() { return name; }

    /**
     * Records a settlement: "from" pays "to" the given amount.
     * This is NOT an expense — it just adjusts balances.
     */
    public void settle(String from, String to, double amount) {
        settlements.add(new DebtTransaction(from, to, amount));
    }
}