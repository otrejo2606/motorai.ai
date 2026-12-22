package ai.motoria.bluebook.domain;

/** How much the figures of a group can be trusted, by the number of listings behind them. */
public enum SampleLevel {
    LOW,
    MEDIUM,
    HIGH;

    public static SampleLevel of(int count, int mediumFrom, int highFrom) {
        if (count >= highFrom) {
            return HIGH;
        }
        return count >= mediumFrom ? MEDIUM : LOW;
    }
}
