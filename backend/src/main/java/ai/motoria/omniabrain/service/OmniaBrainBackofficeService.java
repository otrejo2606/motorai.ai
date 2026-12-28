package ai.motoria.omniabrain.service;

import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.persistence.AuditSubject;
import ai.motoria.common.port.ExternalChargeConfirmationPort;
import ai.motoria.common.port.UserContactPort;
import ai.motoria.omniabrain.domain.AgencyContract;
import ai.motoria.omniabrain.domain.AgencyContractStatus;
import ai.motoria.omniabrain.domain.ContractSource;
import ai.motoria.omniabrain.domain.IntegrationLogEntry;
import ai.motoria.omniabrain.domain.LogDirection;
import ai.motoria.omniabrain.domain.OutboundEvent;
import ai.motoria.omniabrain.domain.OutboundStatus;
import ai.motoria.omniabrain.dto.OmniaBrainRequests;
import ai.motoria.omniabrain.dto.OmniaBrainViews;
import ai.motoria.omniabrain.integration.OmniaBrainEventTypes;
import ai.motoria.omniabrain.integration.OmniaBrainPort;
import ai.motoria.omniabrain.repository.IntegrationAlertRepository;
import ai.motoria.omniabrain.repository.IntegrationLogRepository;
import ai.motoria.omniabrain.repository.OutboundEventRepository;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;

/**
 * Backoffice page «Integración OmniaBrain» (task 2.3): status, outbox with retry, log, alerts and the manual actions of
 * the manual adapter. Every operator action is logged with the operator.
 */
@ApplicationScoped
public class OmniaBrainBackofficeService {

    static final String ERROR_DISABLED = "OMNIABRAIN_DISABLED";
    static final String ERROR_NOT_MANUAL = "OMNIABRAIN_NOT_MANUAL";
    static final String ERROR_NOT_FOUND = "OMNIABRAIN_NOT_FOUND";
    static final String ERROR_INVALID_STATE = "OMNIABRAIN_INVALID_STATE";
    static final String ERROR_REFERENCE_REQUIRED = "OMNIABRAIN_PAYMENT_REFERENCE_REQUIRED";

    @Inject
    OmniaBrainSettings settings;

    @Inject
    OutboundEventRepository outbound;

    @Inject
    IntegrationLogRepository logs;

    @Inject
    IntegrationAlertRepository alerts;

    @Inject
    IntegrationLog log;

    @Inject
    ContractService contracts;

    @Inject
    ExternalChargeConfirmationPort charges;

    @Inject
    OmniaBrainPort omniaBrain;

    @Inject
    UserContactPort contacts;

    @Inject
    DailyReconciliation reconciliation;

    @ConfigProperty(name = "motoria.payment.provider", defaultValue = "none")
    String paymentProvider;

    @Transactional
    public OmniaBrainViews.Status status() {
        Map<String, Long> counts = new LinkedHashMap<>();
        outbound.countByStatus().forEach((status, count) -> counts.put(status.name(), count));
        boolean signing = settings.outboundSecret().isPresent() && settings.webhookSecret().isPresent();
        return new OmniaBrainViews.Status(settings.enabled(), settings.adapter(), settings.simulator(),
                settings.enabled() && "omniabrain".equalsIgnoreCase(paymentProvider.trim()), signing,
                "/integrations/omniabrain/webhook", counts, alerts.countOpen());
    }

    @Transactional
    public PageResponse<OmniaBrainViews.Outbound> outbox(OutboundStatus status, String type, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 200);
        PanacheQuery<OutboundEvent> query = outbound.page(status, type, safePage, safeSize);
        return new PageResponse<>(query.list().stream().map(OmniaBrainViews.Outbound::of).toList(), safePage, safeSize,
                query.count());
    }

    @Transactional
    public OmniaBrainViews.Outbound retry(UUID id) {
        OutboundEvent event = event(id);
        try {
            event.retry(Instant.now());
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(ERROR_INVALID_STATE, exception.getMessage());
        }
        log.record(LogDirection.OPERATOR, event.getEventType(), id.toString(), event.getReference(), "RETRY", null);
        return OmniaBrainViews.Outbound.of(event);
    }

    /** Manual adapter: the operator loaded the event in OmniaBrain by hand. */
    @Transactional
    public OmniaBrainViews.Outbound markHandled(UUID id) {
        OutboundEvent event = event(id);
        Instant now = Instant.now();
        try {
            event.markHandled(now);
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(ERROR_INVALID_STATE, exception.getMessage());
        }
        alerts.openFor(id).forEach(alert -> alert.resolve(AuditSubject.current(), now));
        log.record(LogDirection.OPERATOR, event.getEventType(), id.toString(), event.getReference(), "HANDLED", null);
        return OmniaBrainViews.Outbound.of(event);
    }

    @Transactional
    public PageResponse<OmniaBrainViews.LogEntry> log(LogDirection direction, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 200);
        PanacheQuery<IntegrationLogEntry> query = logs.page(direction, safePage, safeSize);
        return new PageResponse<>(query.list().stream().map(OmniaBrainViews.LogEntry::of).toList(), safePage, safeSize,
                query.count());
    }

    @Transactional
    public List<OmniaBrainViews.Alert> alerts(boolean openOnly) {
        return alerts.list(openOnly, 200).stream().map(OmniaBrainViews.Alert::of).toList();
    }

    @Transactional
    public OmniaBrainViews.Alert resolveAlert(UUID id) {
        var alert = alerts.findByIdOptional(id)
                .orElseThrow(() -> new NotFoundException(ERROR_NOT_FOUND, "Alert not found"));
        alert.resolve(AuditSubject.current(), Instant.now());
        log.record(LogDirection.OPERATOR, alert.getEventType(), alert.getOutboxId().toString(), alert.getReference(),
                "ALERT_RESOLVED", alert.getKind().name());
        return OmniaBrainViews.Alert.of(alert);
    }

    /** Runs the daily reconciliation now. */
    public int reconcileNow() {
        requireEnabled();
        return reconciliation.run(Instant.now());
    }

    // ---------- manual adapter ----------

    @Transactional
    public String markChargePaid(UUID chargeId, OmniaBrainRequests.MarkChargePaid request) {
        requireManual();
        if (request.paymentReference() == null || request.paymentReference().isBlank()) {
            throw new ai.motoria.common.exception.InvalidRequestException(ERROR_REFERENCE_REQUIRED,
                    "The reference of the payment is required");
        }
        String reference = request.paymentReference().strip();
        String outcome = applyCharge(new ExternalChargeConfirmationPort.ChargeEvent("MAN-" + UUID.randomUUID(),
                ExternalChargeConfirmationPort.Kind.PAID, chargeId, null, null, null, request.invoiceKey(),
                httpsOrNull(request.invoiceUrl())));
        log.record(LogDirection.OPERATOR, OmniaBrainEventTypes.CHARGE_PAID, null, chargeId.toString(), outcome,
                limit("Referencia del pago: " + reference
                        + (request.note() == null || request.note().isBlank() ? "" : " · " + request.note().strip()),
                        500));
        return outcome;
    }

    @Transactional
    public String markChargeRefunded(UUID chargeId, OmniaBrainRequests.MarkChargeRefunded request) {
        requireManual();
        String outcome = applyCharge(new ExternalChargeConfirmationPort.ChargeEvent("MAN-" + UUID.randomUUID(),
                ExternalChargeConfirmationPort.Kind.REFUNDED, chargeId, null, null, null, request.creditNoteKey(),
                httpsOrNull(request.creditNoteUrl())));
        outbound.findByKey("refund:" + chargeId).filter(event -> event.getStatus() == OutboundStatus.MANUAL)
                .ifPresent(event -> event.markHandled(Instant.now()));
        log.record(LogDirection.OPERATOR, OmniaBrainEventTypes.CHARGE_REFUNDED, null, chargeId.toString(), outcome,
                null);
        return outcome;
    }

    private String applyCharge(ExternalChargeConfirmationPort.ChargeEvent event) {
        try {
            return charges.apply(event);
        } catch (NoSuchElementException exception) {
            throw new NotFoundException(ERROR_NOT_FOUND, "Charge not found or not an OmniaBrain charge");
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(ERROR_INVALID_STATE, exception.getMessage());
        }
    }

    // ---------- contracts ----------

    @Transactional
    public List<OmniaBrainViews.Contract> contracts() {
        return contracts.recent(200).stream()
                .map(contract -> OmniaBrainViews.Contract.of(contract, contracts.plan(contract).orElse(null))).toList();
    }

    /**
     * Records an agency contract by hand (manual mode, or to correct a missing webhook). The agency is also reported as
     * a billable customer.
     */
    @Transactional
    public OmniaBrainViews.Contract setContract(UUID dealerId, OmniaBrainRequests.SetContract request) {
        requireEnabled();
        AgencyContract.Change change = new AgencyContract.Change(request.contractRef(),
                AgencyContractStatus.valueOf(request.status()), request.plan(), request.maxListings(), null,
                request.periodEnd(), Instant.now(), ContractSource.MANUAL);
        try {
            contracts.apply(dealerId, change, LogDirection.OPERATOR, null);
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(ERROR_INVALID_STATE, exception.getMessage());
        } catch (IllegalArgumentException exception) {
            throw new BusinessRuleException(ERROR_INVALID_STATE, exception.getMessage());
        }
        contacts.findContact(dealerId).ifPresent(contact -> omniaBrain.upsertCustomer(
                new OmniaBrainPort.Customer(dealerId, contact.fullName(), contact.email(), null)));
        return contracts.get(dealerId)
                .map(contract -> OmniaBrainViews.Contract.of(contract, contracts.plan(contract).orElse(null)))
                .orElseThrow();
    }

    private OutboundEvent event(UUID id) {
        return outbound.findByIdOptional(id)
                .orElseThrow(() -> new NotFoundException(ERROR_NOT_FOUND, "Event not found"));
    }

    private void requireEnabled() {
        if (!settings.enabled()) {
            throw new BusinessRuleException(ERROR_DISABLED, "The OmniaBrain integration is disabled");
        }
    }

    private void requireManual() {
        requireEnabled();
        if (!OmniaBrainSettings.MANUAL.equals(settings.adapter())) {
            throw new BusinessRuleException(ERROR_NOT_MANUAL, "Only the manual adapter records payments by hand");
        }
    }

    private static String httpsOrNull(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        if (!url.strip().startsWith("https://")) {
            throw new BusinessRuleException(ERROR_INVALID_STATE, "The document link must start with https://");
        }
        return url.strip();
    }

    private static String limit(String text, int max) {
        return text.length() > max ? text.substring(0, max) : text;
    }
}
