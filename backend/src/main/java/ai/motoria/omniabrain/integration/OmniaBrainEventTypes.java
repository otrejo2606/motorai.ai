package ai.motoria.omniabrain.integration;

import java.util.Set;

/**
 * Event names of the integration. Provisional until OmniaBrain's documentation (owner gate 0.1) fixes them; the http
 * adapter maps each family to a configurable path.
 */
public final class OmniaBrainEventTypes {

    // outbound
    public static final String CUSTOMER_UPSERTED = "customer.upserted";
    public static final String CHARGE_REQUESTED = "charge.requested";
    public static final String CHARGE_REFUND_REQUESTED = "charge.refund_requested";
    public static final String USAGE_REPORTED = "usage.reported";
    public static final String ATTRIBUTION_REPORTED = "attribution.reported";
    public static final String TICKET_OPENED = "ticket.opened";
    public static final String TICKET_UPDATED = "ticket.updated";
    /** Online insurance quote for Broker Nexus, OmniaBrain's broker (add-respaldo-aliados D14). */
    public static final String INSURANCE_QUOTE_REQUESTED = "insurance.quote.requested";
    /** The client chose an option: the broker (GSI) formalizes it. */
    public static final String INSURANCE_QUOTE_CHOSEN = "insurance.quote.chosen";
    /** Monthly settlement of a bank's remuneration (add-estudio-crediticio D13): OmniaBrain invoices and collects. */
    public static final String SETTLEMENT_READY = "settlement.ready";

    // inbound
    public static final String CHARGE_PAID = "charge.paid";
    public static final String CHARGE_FAILED = "charge.failed";
    public static final String CHARGE_REFUNDED = "charge.refunded";
    public static final String CONTRACT_STATUS_CHANGED = "contract.status_changed";
    public static final String TICKET_STATUS_CHANGED = "ticket.status_changed";
    public static final String RECONCILIATION_CONFIRMED = "reconciliation.confirmed";
    public static final String EVENT_CONFIRMED = "event.confirmed";
    /** Broker Nexus' options of an online quote. */
    public static final String INSURANCE_QUOTE_READY = "insurance.quote.ready";
    /** Broker Nexus could not quote. */
    public static final String INSURANCE_QUOTE_FAILED = "insurance.quote.failed";

    public static final Set<String> INBOUND = Set.of(CHARGE_PAID, CHARGE_FAILED, CHARGE_REFUNDED,
            CONTRACT_STATUS_CHANGED, TICKET_STATUS_CHANGED, RECONCILIATION_CONFIRMED, EVENT_CONFIRMED,
            INSURANCE_QUOTE_READY, INSURANCE_QUOTE_FAILED);

    /** Version of the payload schema Motoria writes; raised when a payload changes in an incompatible way. */
    public static final int SCHEMA_VERSION = 1;

    private OmniaBrainEventTypes() {
    }
}
