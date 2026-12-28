package ai.motoria.coverage.integration;

/**
 * Insurer or authorized channel (design D7). Pilot: {@link ManualPartnerAdapter}. Second stage: an API adapter
 * ({@code quote}, {@code accept}, {@code status}) with signed webhooks, without changing the model.
 */
public interface InsurancePartnerPort {

    PartnerHandoff requestQuote(PartnerDispatch dispatch);
}
