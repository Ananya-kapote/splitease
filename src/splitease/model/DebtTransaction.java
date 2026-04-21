package splitease.model;

public class DebtTransaction {
    private String from;
    private String to;
    private double amount;

    public DebtTransaction(String from, String to, double amount) {
        this.from = from;
        this.to = to;
        this.amount = amount;
    }

    public String getFrom() { return from; }
    public String getTo() { return to; }
    public double getAmount() { return amount; }
}
