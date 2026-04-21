package splitease.model;

import java.util.List;
import java.util.Map;

public interface SplitStrategy {
    String getType();
    Map<String, Double> calculateShares(double totalAmount, List<String> members);
}
