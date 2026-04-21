package splitease.model;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class EqualSplit implements SplitStrategy {
    @Override
    public String getType() { return "Equal"; }

    @Override
public Map<String, Double> calculateShares(double totalAmount, List<String> members) {
    Map<String, Double> shares = new LinkedHashMap<>();

    int n = members.size();
    double rawShare = totalAmount / n;

    double roundedShare = Math.floor(rawShare * 100.0) / 100.0;
    double totalAssigned = roundedShare * n;
    double remainder = Math.round((totalAmount - totalAssigned) * 100.0) / 100.0;

    for (int i = 0; i < members.size(); i++) {
        double share = roundedShare;

        if (remainder > 0) {
            share += 0.01;
            remainder -= 0.01;
        }

        shares.put(members.get(i), share);
    }

    return shares;
}
}
