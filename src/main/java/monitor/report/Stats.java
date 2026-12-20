package monitor.report;

import java.util.List;

public final class Stats {

    private Stats() {}

    public static Double uptimePercent(int ok, int total) {
        if (total == 0) {
            return null;
        }
        return Math.round(ok * 10000.0 / total) / 100.0;
    }

    public static Long percentile(List<Long> sortedValues, double p) {
        if (sortedValues.isEmpty()) {
            return null;
        }
        int rank = (int) Math.ceil(p * sortedValues.size());
        return sortedValues.get(Math.max(rank, 1) - 1);
    }

    public static Long average(List<Long> values) {
        if (values.isEmpty()) {
            return null;
        }
        return Math.round(values.stream().mapToLong(Long::longValue).average().orElse(0));
    }
}
