package ai.motoria.common.port;

/**
 * Damages of a completed inspection by severity (add-comparador-precio, design D5): findings confirmed or still
 * proposed by the model; the ones the analyst dismissed do not count, like in the buyer report.
 */
public record DamageSummary(int minor, int moderate, int severe, int structural) {

    public static final DamageSummary NONE = new DamageSummary(0, 0, 0, 0);

    public int total() {
        return minor + moderate + severe + structural;
    }
}
