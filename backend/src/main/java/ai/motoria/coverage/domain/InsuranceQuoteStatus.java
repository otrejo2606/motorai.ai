package ai.motoria.coverage.domain;

import java.util.Map;
import java.util.Set;

/**
 * Online insurance quote (add-respaldo-aliados, design D14). QUOTING while the adapter answers (the simulator answers at
 * once; Broker Nexus answers by webhook; the manual adapter waits for the backoffice), QUOTED with the options, CHOSEN
 * when the client picks one for GSI to formalize, EXPIRED when the options lapse (or nobody answered in time) and FAILED
 * when the adapter could not quote. A quote is never a policy.
 */
public enum InsuranceQuoteStatus {
    QUOTING,
    QUOTED,
    CHOSEN,
    EXPIRED,
    FAILED;

    private static final Map<InsuranceQuoteStatus, Set<InsuranceQuoteStatus>> NEXT = Map.of(
            QUOTING, Set.of(QUOTED, EXPIRED, FAILED),
            QUOTED, Set.of(CHOSEN, EXPIRED),
            CHOSEN, Set.of(),
            EXPIRED, Set.of(),
            FAILED, Set.of());

    public boolean canMoveTo(InsuranceQuoteStatus to) {
        return NEXT.get(this).contains(to);
    }

    public boolean isFinal() {
        return NEXT.get(this).isEmpty();
    }
}
