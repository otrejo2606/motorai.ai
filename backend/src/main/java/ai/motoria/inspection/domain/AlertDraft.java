package ai.motoria.inspection.domain;

/**
 * Alert computed by a rule before it is stored.
 *
 * @param detail subject of the alert (for example the photo slot), or null
 */
public record AlertDraft(
        AlertCode code,
        String detail) {

    public static AlertDraft of(AlertCode code) {
        return new AlertDraft(code, null);
    }

    public static AlertDraft of(AlertCode code, String detail) {
        return new AlertDraft(code, detail);
    }
}
