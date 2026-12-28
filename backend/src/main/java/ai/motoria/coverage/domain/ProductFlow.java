package ai.motoria.coverage.domain;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Strict state machine of each product (add-respaldo-aliados, design D3). A pending quote never means coverage: only
 * ISSUED (insurance) and ACTIVE (warranty) with a contract are shown as covered.
 * <ul>
 *     <li>Insurance: REQUESTED → SENT → QUOTED → ACCEPTED → ISSUED</li>
 *     <li>Warranty: REQUESTED → ELIGIBILITY_CHECK → OFFERED → ACCEPTED → ACTIVE</li>
 *     <li>Financing (mirror of the credit request): SENT → IN_REVIEW → PREAPPROVED → DISBURSED</li>
 * </ul>
 * Every open status may leave through DECLINED_BY_PARTNER, DECLINED_BY_BUYER, EXPIRED or CANCELLED; an issued policy
 * or an active warranty may still be CANCELLED (an annulment for the reconciliation).
 */
public final class ProductFlow {

    private static final Set<RequestStatus> EXITS = EnumSet.of(RequestStatus.DECLINED_BY_PARTNER,
            RequestStatus.DECLINED_BY_BUYER, RequestStatus.EXPIRED, RequestStatus.CANCELLED);

    private static final Map<CoverageProduct, Map<RequestStatus, Set<RequestStatus>>> FLOWS =
            new EnumMap<>(CoverageProduct.class);

    static {
        FLOWS.put(CoverageProduct.INSURANCE, chain(List.of(RequestStatus.REQUESTED, RequestStatus.SENT,
                RequestStatus.QUOTED, RequestStatus.ACCEPTED, RequestStatus.ISSUED)));
        FLOWS.put(CoverageProduct.WARRANTY, chain(List.of(RequestStatus.REQUESTED, RequestStatus.ELIGIBILITY_CHECK,
                RequestStatus.OFFERED, RequestStatus.ACCEPTED, RequestStatus.ACTIVE)));
        Map<RequestStatus, Set<RequestStatus>> financing = chain(List.of(RequestStatus.SENT, RequestStatus.IN_REVIEW,
                RequestStatus.PREAPPROVED, RequestStatus.DISBURSED));
        financing.get(RequestStatus.SENT).add(RequestStatus.PREAPPROVED);
        // add-estudio-crediticio D11: the bank can report the formalization without a preapproval first.
        financing.get(RequestStatus.SENT).add(RequestStatus.DISBURSED);
        financing.get(RequestStatus.IN_REVIEW).add(RequestStatus.DISBURSED);
        financing.get(RequestStatus.DISBURSED).remove(RequestStatus.CANCELLED);
        FLOWS.put(CoverageProduct.FINANCING, financing);
    }

    private ProductFlow() {
    }

    private static Map<RequestStatus, Set<RequestStatus>> chain(List<RequestStatus> steps) {
        Map<RequestStatus, Set<RequestStatus>> flow = new EnumMap<>(RequestStatus.class);
        for (int index = 0; index < steps.size(); index++) {
            RequestStatus step = steps.get(index);
            Set<RequestStatus> next = EnumSet.noneOf(RequestStatus.class);
            if (index + 1 < steps.size()) {
                next.add(steps.get(index + 1));
                next.addAll(EXITS);
            } else {
                next.add(RequestStatus.CANCELLED);
            }
            flow.put(step, next);
        }
        for (RequestStatus exit : EXITS) {
            flow.put(exit, EnumSet.noneOf(RequestStatus.class));
        }
        return flow;
    }

    public static RequestStatus initial(CoverageProduct product) {
        return product == CoverageProduct.FINANCING ? RequestStatus.SENT : RequestStatus.REQUESTED;
    }

    /** The statuses this product uses (the others are rejected). */
    public static Set<RequestStatus> statuses(CoverageProduct product) {
        return FLOWS.get(product).keySet();
    }

    public static boolean canMove(CoverageProduct product, RequestStatus from, RequestStatus to) {
        Set<RequestStatus> next = FLOWS.get(product).get(from);
        return next != null && next.contains(to);
    }

    /** The status in which this product is covered (policy issued, warranty active, loan disbursed). */
    public static RequestStatus coveredStatus(CoverageProduct product) {
        return switch (product) {
            case INSURANCE -> RequestStatus.ISSUED;
            case WARRANTY -> RequestStatus.ACTIVE;
            case FINANCING -> RequestStatus.DISBURSED;
        };
    }

    /** The status in which a partner's offer waits for the buyer. */
    public static RequestStatus offeredStatus(CoverageProduct product) {
        return switch (product) {
            case INSURANCE -> RequestStatus.QUOTED;
            case WARRANTY -> RequestStatus.OFFERED;
            case FINANCING -> RequestStatus.PREAPPROVED;
        };
    }
}
