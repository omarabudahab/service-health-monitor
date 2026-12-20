package monitor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import monitor.HealthState.Transition;
import org.junit.jupiter.api.Test;

class HealthStateTest {

    @Test
    void goesDownOnlyAfterThresholdConsecutiveFailures() {
        HealthState state = new HealthState();
        assertEquals(Transition.NONE, state.record(false, 3));
        assertEquals(Transition.NONE, state.record(false, 3));
        assertFalse(state.isDown());
        assertEquals(Transition.WENT_DOWN, state.record(false, 3));
        assertTrue(state.isDown());
    }

    @Test
    void successInTheMiddleResetsTheCounter() {
        HealthState state = new HealthState();
        state.record(false, 3);
        state.record(false, 3);
        state.record(true, 3);
        assertEquals(0, state.consecutiveFailures());
        assertEquals(Transition.NONE, state.record(false, 3));
        assertFalse(state.isDown());
    }

    @Test
    void reportsDownOnceAndRecoversOnce() {
        HealthState state = new HealthState();
        state.record(false, 1);
        assertEquals(Transition.NONE, state.record(false, 1));
        assertEquals(Transition.RECOVERED, state.record(true, 1));
        assertEquals(Transition.NONE, state.record(true, 1));
        assertFalse(state.isDown());
    }
}
