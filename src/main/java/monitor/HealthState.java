package monitor;

public class HealthState {

    public enum Transition { NONE, WENT_DOWN, RECOVERED }

    private int failures;
    private boolean down;

    public Transition record(boolean ok, int failuresToDown) {
        if (ok) {
            failures = 0;
            if (down) {
                down = false;
                return Transition.RECOVERED;
            }
            return Transition.NONE;
        }
        failures++;
        if (!down && failures >= failuresToDown) {
            down = true;
            return Transition.WENT_DOWN;
        }
        return Transition.NONE;
    }

    public boolean isDown() {
        return down;
    }

    public int consecutiveFailures() {
        return failures;
    }
}
