package ai.motoria.ai.domain;

/**
 * Use cases recorded in {@code ai.ai_inference}. add-comparador-precio (design D9) adds PRICE_ESTIMATE (fair price by
 * Motoria's own rules, no model call) and BUYER_RECOMMENDATION (rules decide, the LLM only words the explanation). The
 * column has no CHECK, so no migration is needed for new values.
 */
public enum AiUseCase {
    REGISTRY_EXTRACTION,
    LISTING_COPY,
    INSPECTION_VISION,
    PRICE_ESTIMATE,
    BUYER_RECOMMENDATION,
    /** add-lectura-obd: reading of a scanner report the rules could not read (photo, scanned PDF, odd text). */
    OBD_REPORT_READING,
    /** add-lectura-tive-dekra: reading of a TIVE card of DEKRA from a photo or a scanned PDF. */
    TIVE_READING
}
