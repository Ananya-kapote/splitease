package splitease.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class Expense {
    private String description;
    private double amount;
    private String paidBy;
    private SplitStrategy splitStrategy;
    private List<String> members;
    private Map<String, Double> shares;
    private String category;

    public Expense(String description, double amount, String paidBy,
                   SplitStrategy splitStrategy, List<String> members, String category) {
        this.description = description;
        this.amount = amount;
        this.paidBy = paidBy;
        this.splitStrategy = splitStrategy;
        this.members = new ArrayList<>(members);
        this.category = category;
        this.shares = splitStrategy.calculateShares(amount, members);
    }

    public String getDescription() { return description; }
    public double getAmount() { return amount; }
    public String getPaidBy() { return paidBy; }
    public String getSplitType() { return splitStrategy.getType(); }
    public List<String> getMembers() { return members; }
    public Map<String, Double> getShares() { return shares; }
    public String getCategory() { return category; }
    public double getSharePerPerson() { return members.isEmpty() ? 0 : amount / members.size(); }

    @Override
    public String toString() {
    String descText = (description == null || description.isBlank()) ? "Untitled Expense" : description;
    return descText + " — ₹" + String.format("%.0f", amount) + " (paid by " + paidBy + ")";
}
}
