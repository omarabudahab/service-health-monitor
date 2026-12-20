package monitor.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import org.junit.jupiter.api.Test;

class StatsTest {

    @Test
    void uptimePercentIsRoundedToTwoDecimals() {
        assertEquals(100.0, Stats.uptimePercent(10, 10));
        assertEquals(97.0, Stats.uptimePercent(97, 100));
        assertEquals(66.67, Stats.uptimePercent(2, 3));
        assertEquals(0.0, Stats.uptimePercent(0, 5));
        assertNull(Stats.uptimePercent(0, 0));
    }

    @Test
    void percentilesUseNearestRank() {
        List<Long> values = List.of(10L, 20L, 30L, 40L, 50L, 60L, 70L, 80L, 90L, 100L);
        assertEquals(50L, Stats.percentile(values, 0.50));
        assertEquals(100L, Stats.percentile(values, 0.95));
        assertEquals(10L, Stats.percentile(values, 0.0));
        assertEquals(7L, Stats.percentile(List.of(7L), 0.95));
        assertNull(Stats.percentile(List.of(), 0.5));
    }

    @Test
    void averageRoundsToWholeMilliseconds() {
        assertEquals(20L, Stats.average(List.of(10L, 20L, 30L)));
        assertNull(Stats.average(List.of()));
    }
}
