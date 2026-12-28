package ai.motoria.coverage.integration;

/**
 * Warranty provider (design D7). Pilot: {@link ManualPartnerAdapter}. Second stage: an API adapter
 * ({@code eligibility}, {@code offer}, {@code activate}, {@code claim}).
 */
public interface WarrantyProviderPort {

    PartnerHandoff requestEligibility(PartnerDispatch dispatch);
}
