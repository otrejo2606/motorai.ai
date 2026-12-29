package ai.motoria.payment.service;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.DependencyUnavailableException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.MotoriaException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.persistence.UniqueViolations;
import ai.motoria.common.port.ChargePort;
import ai.motoria.common.port.ChargeRequest;
import ai.motoria.common.port.ChargeSnapshot;
import ai.motoria.common.port.PaidServicePort;
import ai.motoria.payment.domain.Charge;
import ai.motoria.payment.domain.ChargeStatus;
import ai.motoria.payment.domain.ProviderEvent;
import ai.motoria.payment.domain.ProviderEventOutcome;
import ai.motoria.payment.exception.PaymentErrorCodes;
import ai.motoria.common.signal.ChargePaidSignal;
import ai.motoria.payment.integration.PaymentGateway;
import ai.motoria.payment.integration.PaymentGateway.GatewayEvent;
import ai.motoria.payment.repository.ChargeRepository;
import ai.motoria.payment.repository.ProviderEventRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Lifecycle of a charge (add-cobros-motoria, design D2 to D5). Rules that keep Motoria from losing money:
 * <ul>
 *   <li>the amount comes from configuration and is fixed when the charge opens;</li>
 *   <li>the service starts only when a signed provider event reports exactly that amount and currency;</li>
 *   <li>each provider event is processed once (unique provider and event id);</li>
 *   <li>money that cannot buy a service (late payment, wrong amount, reference no longer valid) is refunded, never
 *       kept: exactly what was received goes back, and the refund is retried (with a growing wait and a limit of
 *       attempts, see {@link RefundDispatcher}) until the provider accepts it.</li>
 * </ul>
 */
@ApplicationScoped
public class ChargeService implements ChargePort {

    static final Set<String> CURRENCIES = Set.of("CRC", "USD");

    @Inject
    ChargeRepository chargeRepository;

    @Inject
    ProviderEventRepository eventRepository;

    @Inject
    PaymentGateways gateways;

    @Inject
    PaymentSettings settings;

    @Inject
    Instance<PaidServicePort> services;

    @Inject
    Event<ChargePaidSignal> paidSignal;

    /** Observed after the commit by {@link RefundDispatcher}, which calls the provider outside the transaction. */
    @Inject
    Event<RefundDue> refundDue;

    /** Attempts of one refund before it stops being retried automatically and an error asks for manual action. */
    @ConfigProperty(name = "motoria.payment.refund.max-attempts", defaultValue = "12")
    int refundMaxAttempts = 12;

    /** Wait before the second attempt; it doubles for each attempt after that, up to {@link #refundBackoffMax}. */
    @ConfigProperty(name = "motoria.payment.refund.backoff", defaultValue = "PT5M")
    Duration refundBackoff = Duration.ofMinutes(5);

    @ConfigProperty(name = "motoria.payment.refund.backoff-max", defaultValue = "PT6H")
    Duration refundBackoffMax = Duration.ofHours(6);

    @Override
    public boolean available() {
        return gateways.active().isPresent();
    }

    @Override
    public boolean available(ChargePurpose purpose) {
        return gateways.forPurpose(purpose).isPresent();
    }

    @Override
    @Transactional(Transactional.TxType.MANDATORY)
    public ChargeSnapshot open(ChargeRequest request) {
        PaymentGateway gateway = gateways.forPurpose(request.purpose())
                .orElseThrow(() -> new BusinessRuleException(PaymentErrorCodes.PAYMENT_NOT_AVAILABLE,
                        "Online payment is not available yet"));
        if (!CURRENCIES.contains(request.currency())) {
            throw new IllegalArgumentException("Unsupported currency " + request.currency());
        }
        Instant now = Instant.now();
        Charge charge = Charge.open(request.purpose(), request.referenceId(), request.payerId(), request.amount(),
                request.currency(), request.description(), gateway.name(), now.plus(settings.checkoutTtl()));
        try {
            chargeRepository.persistAndFlush(charge);
        } catch (PersistenceException exception) {
            if (UniqueViolations.isUniqueViolation(exception)) {
                throw new InvalidStateException(PaymentErrorCodes.PAYMENT_CHARGE_ALREADY_OPEN,
                        "The service already has an open charge");
            }
            throw exception;
        }
        PaymentGateway.Checkout checkout;
        try {
            checkout = gateway.createCheckout(new PaymentGateway.CheckoutRequest(charge.getId(), charge.getAmount(),
                    charge.getCurrency(), charge.getDescription(), settings.returnUrl(charge.getId()),
                    charge.getPurpose(), charge.getPayerId(), charge.getExpiresAt()));
        } catch (RuntimeException exception) {
            throw new DependencyUnavailableException(PaymentErrorCodes.PAYMENT_PROVIDER_UNAVAILABLE,
                    "The payment provider is not available", exception);
        }
        charge.attachCheckout(checkout.providerRef(), checkout.url());
        Log.infov("payment.charge.opened charge={0} purpose={1} amount={2} {3}", charge.getId(), charge.getPurpose(),
                charge.getAmount(), charge.getCurrency());
        return snapshot(charge);
    }

    @Override
    @Transactional
    public Optional<ChargeSnapshot> find(UUID chargeId) {
        return chargeRepository.findByIdOptional(chargeId).map(ChargeService::snapshot);
    }

    @Transactional
    public Charge get(UUID chargeId) {
        return chargeRepository.findByIdOptional(chargeId)
                .orElseThrow(() -> new NotFoundException(PaymentErrorCodes.PAYMENT_CHARGE_NOT_FOUND, "Charge not found"));
    }

    /**
     * A verified provider event. Runs in one transaction with the service unlock: if the module of the service fails,
     * nothing is recorded and the provider delivers the event again.
     *
     * @return the outcome, or empty when the event had already been processed
     */
    @Transactional
    public Optional<ProviderEventOutcome> process(String provider, GatewayEvent event) {
        if (eventRepository.exists(provider, event.eventId())) {
            return Optional.empty();
        }
        Instant now = Instant.now();
        Optional<Charge> found = event.chargeId() == null ? Optional.empty() : chargeRepository.lock(event.chargeId());
        ProviderEventOutcome outcome;
        if (found.isEmpty() || !found.get().getProvider().equalsIgnoreCase(provider)) {
            outcome = ProviderEventOutcome.IGNORED;
            Log.warnv("payment.event.unknown_charge provider={0} event={1}", provider, event.eventId());
        } else {
            outcome = apply(found.get(), event, now);
            found.get().recordInvoiceKey(event.invoiceKey());
        }
        eventRepository.persist(ProviderEvent.record(provider, event.eventId(), found.map(Charge::getId).orElse(null),
                event.type().name(), event.amount(), event.currency(), outcome, now));
        return Optional.of(outcome);
    }

    private ProviderEventOutcome apply(Charge charge, GatewayEvent event, Instant now) {
        if (event.type() == PaymentGateway.EventType.NOTICE) {
            // Verified but informative (an attempt declined on the hosted page, held for review, cancelled): recorded,
            // the charge stays as it is. The payer can retry while it is pending.
            Log.infov("payment.event.notice charge={0} event={1}", charge.getId(), event.eventId());
            return ProviderEventOutcome.IGNORED;
        }
        if (event.type() == PaymentGateway.EventType.FAILED) {
            if (charge.getStatus() != ChargeStatus.PENDING) {
                return ProviderEventOutcome.IGNORED;
            }
            charge.markFailed(now);
            service(charge.getPurpose()).onUnpaid(charge.getReferenceId(), charge.getId());
            Log.infov("payment.charge.failed charge={0}", charge.getId());
            return ProviderEventOutcome.FAILED;
        }
        // PAID
        if (charge.getStatus() == ChargeStatus.PENDING || charge.getStatus() == ChargeStatus.EXPIRED
                || charge.getStatus() == ChargeStatus.FAILED) {
            // The provider's reference of the payment itself (for example the transaction id): refunds need it.
            charge.recordProviderRef(event.providerRef());
        }
        if (!charge.matches(event.amount(), event.currency())) {
            Log.warnv("payment.charge.amount_mismatch charge={0} expected={1} {2} reported={3} {4}", charge.getId(),
                    charge.getAmount(), charge.getCurrency(), event.amount(), event.currency());
            switch (charge.getStatus()) {
                case PENDING, EXPIRED, FAILED -> {
                    if (charge.getStatus() == ChargeStatus.PENDING) {
                        service(charge.getPurpose()).onUnpaid(charge.getReferenceId(), charge.getId());
                    }
                    // What goes back is what the provider says it received (a partial approval, for instance), not
                    // the amount of the charge: asking for more is rejected forever and asking for less keeps money.
                    charge.recordReceived(event.amount(), event.currency());
                    charge.requireRefund("Reported amount does not match the charge", now);
                    refundDue.fire(new RefundDue(charge.getId()));
                    return ProviderEventOutcome.AMOUNT_MISMATCH_REFUND;
                }
                default -> {
                    // A second payment with another amount on a settled charge: refunding by reference could return
                    // the wrong payment, so it goes to manual reconciliation.
                    Log.errorv("payment.reconciliation.required charge={0} event={1}", charge.getId(), event.eventId());
                    return ProviderEventOutcome.RECONCILIATION_REQUIRED;
                }
            }
        }
        switch (charge.getStatus()) {
            case PENDING -> {
                charge.markPaid(now);
                boolean delivered = service(charge.getPurpose()).onPaid(charge.getReferenceId(), charge.getId());
                if (!delivered) {
                    charge.requireRefund("The service can no longer be delivered", now);
                    refundDue.fire(new RefundDue(charge.getId()));
                    return ProviderEventOutcome.SERVICE_UNAVAILABLE_REFUND;
                }
                paidSignal.fire(new ChargePaidSignal(charge.getId(), charge.getPurpose(), charge.getReferenceId(),
                        charge.getPayerId(), charge.getAmount(), charge.getCurrency(), now));
                Log.infov("payment.charge.paid charge={0} purpose={1}", charge.getId(), charge.getPurpose());
                return ProviderEventOutcome.PAID;
            }
            case EXPIRED, FAILED -> {
                charge.requireRefund("Paid after the charge was closed", now);
                refundDue.fire(new RefundDue(charge.getId()));
                return ProviderEventOutcome.LATE_PAYMENT_REFUND;
            }
            default -> {
                return ProviderEventOutcome.IGNORED;
            }
        }
    }

    /**
     * Expires one PENDING charge past its deadline and releases its reference. Called by the job, one charge per
     * transaction.
     */
    @Transactional
    public boolean expire(UUID chargeId, Instant now) {
        Charge charge = chargeRepository.lock(chargeId).orElse(null);
        if (charge == null || !charge.isExpired(now)) {
            return false;
        }
        charge.expire(now);
        service(charge.getPurpose()).onUnpaid(charge.getReferenceId(), charge.getId());
        Log.infov("payment.charge.expired charge={0}", charge.getId());
        return true;
    }

    /**
     * Expires a PENDING charge past its deadline that the provider could not be asked about, but only once it has been
     * overdue for {@code grace}: until then the next run asks again instead of expiring a charge that may be paid.
     * After the grace the reference is released anyway; a payment found later is refunded as a late payment.
     */
    @Transactional
    public boolean expireUnverified(UUID chargeId, Instant now, java.time.Duration grace) {
        Charge charge = chargeRepository.lock(chargeId).orElse(null);
        if (charge == null || !charge.isExpired(now) || !charge.getExpiresAt().plus(grace).isBefore(now)) {
            return false;
        }
        charge.expire(now);
        service(charge.getPurpose()).onUnpaid(charge.getReferenceId(), charge.getId());
        Log.warnv("payment.charge.expired_unverified charge={0}: the provider could not be asked", charge.getId());
        return true;
    }

    /** The provider was asked and reported no payment for the charge. */
    @Transactional
    public void markReconciled(UUID chargeId, Instant now) {
        chargeRepository.markReconciled(chargeId, now);
    }

    /**
     * Gives back everything not refunded yet of a paid charge. The provider is called after the caller's transaction
     * commits ({@link RefundDispatcher}); until it accepts, the charge stays REFUND_PENDING and the job retries.
     * <p>
     * {@code dontRollbackOn}: the refusals of this method (unknown charge, nothing left to refund) are thrown before
     * anything changes, so they must not doom the transaction of a caller that catches them — a cancellation is not
     * undone because its refund could not be asked for.
     */
    @Override
    @Transactional(dontRollbackOn = MotoriaException.class)
    public ChargeSnapshot refundPaid(UUID chargeId, String reason) {
        return snapshot(requestRefund(chargeId, null, reason));
    }

    /** Gives back part of a paid charge; see {@link #refundPaid(UUID, String)}. */
    @Override
    @Transactional(dontRollbackOn = MotoriaException.class)
    public ChargeSnapshot refundPaid(UUID chargeId, BigDecimal amount, String reason) {
        return snapshot(requestRefund(chargeId, amount, reason));
    }

    /**
     * @param amount null for everything not refunded yet
     */
    private Charge requestRefund(UUID chargeId, BigDecimal amount, String reason) {
        Charge charge = chargeRepository.lock(chargeId)
                .orElseThrow(() -> new NotFoundException(PaymentErrorCodes.PAYMENT_CHARGE_NOT_FOUND, "Charge not found"));
        boolean partlyRefunded = charge.getStatus() == ChargeStatus.REFUNDED && charge.refundable().signum() > 0;
        // While another refund of the charge is in course the new one is queued behind it (one charge can pay several
        // orders or bookings, each cancelled on its own).
        boolean inCourse = charge.getStatus() == ChargeStatus.REFUND_PENDING;
        boolean whole = amount == null;
        if (charge.getStatus() != ChargeStatus.PAID && !inCourse && !(partlyRefunded && !whole)) {
            throw new InvalidStateException(PaymentErrorCodes.PAYMENT_CHARGE_INVALID_STATE, "Only a paid charge can be refunded");
        }
        Instant now = Instant.now();
        try {
            charge.requireRefund(reason, amount, now);
        } catch (IllegalArgumentException exception) {
            throw new InvalidStateException(PaymentErrorCodes.PAYMENT_CHARGE_INVALID_STATE,
                    "The amount cannot be refunded");
        }
        if (inCourse) {
            Log.infov("payment.refund.queued charge={0} queued={1}", charge.getId(), charge.getRefundQueued());
        } else {
            refundDue.fire(new RefundDue(charge.getId()));
        }
        return charge;
    }

    /**
     * Closes a PENDING charge whose reference no longer takes it (the service module closed its side). The service is
     * not called back; a payment that still arrives is a late payment and is refunded.
     */
    @Override
    @Transactional
    public void closePending(UUID chargeId) {
        if (chargeId == null) {
            return;
        }
        chargeRepository.lock(chargeId).filter(charge -> charge.getStatus() == ChargeStatus.PENDING)
                .ifPresent(charge -> {
                    charge.expire(Instant.now());
                    Log.infov("payment.charge.closed_by_service charge={0}", charge.getId());
                });
    }

    /**
     * ADMIN decision to give back a paid charge (for example a service Motoria could not complete). The service module
     * is not called: whatever was delivered stays delivered. On a charge whose refund is already in course it asks to
     * send it again now, which is the way out for a refund whose automatic retries ran out.
     */
    @Transactional
    public Charge refund(UUID chargeId, String reason) {
        Charge charge = chargeRepository.lock(chargeId)
                .orElseThrow(() -> new NotFoundException(PaymentErrorCodes.PAYMENT_CHARGE_NOT_FOUND, "Charge not found"));
        Instant now = Instant.now();
        if (charge.getStatus() == ChargeStatus.REFUND_PENDING) {
            charge.retryRefundNow(now);
            Log.infov("payment.refund.retry_requested charge={0}", charge.getId());
        } else if (charge.getStatus() == ChargeStatus.PAID) {
            charge.requireRefund(reason, now);
        } else {
            throw new InvalidStateException(PaymentErrorCodes.PAYMENT_CHARGE_INVALID_STATE, "Only a paid charge can be refunded");
        }
        refundDue.fire(new RefundDue(charge.getId()));
        return charge;
    }

    // ---------- sending refunds (RefundDispatcher) ----------

    /** One attempt to send the refund in course of a charge. */
    public record RefundAttempt(String provider, PaymentGateway.RefundRequest request, int number, boolean last) {
    }

    /**
     * Claims the next attempt of the refund in course, in its own short transaction: counts it and sets when the
     * following one may run, before the provider is called. Empty when there is nothing to send now (no refund in
     * course, not due yet, or its attempts ran out).
     */
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public Optional<RefundAttempt> claimRefund(UUID chargeId, Instant now) {
        Charge charge = chargeRepository.lock(chargeId).orElse(null);
        if (charge == null || !charge.refundDue(now) || charge.getRefundAttempts() >= refundMaxAttempts) {
            return Optional.empty();
        }
        int number = charge.beginRefundAttempt(now, refundBackoff(charge.getRefundAttempts() + 1));
        BigDecimal refunded = charge.getRefundedTotal() == null ? BigDecimal.ZERO : charge.getRefundedTotal();
        return Optional.of(new RefundAttempt(charge.getProvider(), new PaymentGateway.RefundRequest(charge.getId(),
                charge.getProviderRef(), charge.currentRefund(), charge.refundCurrency(), charge.paidAmount(), refunded,
                charge.refundSequence()), number, number >= refundMaxAttempts));
    }

    public int refundMaxAttempts() {
        return refundMaxAttempts;
    }

    /** Wait after attempt {@code number}: the base, doubled for each attempt after the first, up to the maximum. */
    Duration refundBackoff(int number) {
        Duration wait = refundBackoff;
        for (int step = 1; step < number && wait.compareTo(refundBackoffMax) < 0; step++) {
            wait = wait.multipliedBy(2);
        }
        return wait.compareTo(refundBackoffMax) > 0 ? refundBackoffMax : wait;
    }

    /**
     * Records that the provider accepted refund number {@code sequence} of the charge. Nothing changes if the charge
     * moved on meanwhile (another instance recorded it).
     */
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public boolean completeRefund(UUID chargeId, int sequence, Instant now) {
        Charge charge = chargeRepository.lock(chargeId).orElse(null);
        if (charge == null || charge.getStatus() != ChargeStatus.REFUND_PENDING || charge.refundSequence() != sequence) {
            return false;
        }
        BigDecimal amount = charge.currentRefund();
        charge.markRefunded(now);
        Log.infov("payment.charge.refunded charge={0} amount={1} {2}", charge.getId(), amount, charge.refundCurrency());
        return true;
    }

    /** The provider confirms this refund later by its own means: it is asked again, never counted as exhausted. */
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void keepRefundWaiting(UUID chargeId, int sequence) {
        chargeRepository.lock(chargeId)
                .filter(charge -> charge.getStatus() == ChargeStatus.REFUND_PENDING && charge.refundSequence() == sequence)
                .ifPresent(charge -> charge.keepRefundWaiting(refundMaxAttempts));
    }

    /**
     * For a provider whose refund is work on Motoria's own database (OmniaBrain: outbox and log): the call and its
     * result in one transaction.
     */
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public PaymentGateway.RefundResult refundInTransaction(RefundAttempt attempt, PaymentGateway gateway, Instant now) {
        PaymentGateway.RefundRequest request = attempt.request();
        Charge charge = chargeRepository.lock(request.chargeId()).orElse(null);
        if (charge == null || charge.getStatus() != ChargeStatus.REFUND_PENDING
                || charge.refundSequence() != request.sequence()) {
            return null;
        }
        PaymentGateway.RefundResult result;
        try {
            result = gateway.refund(request);
        } catch (RuntimeException exception) {
            Log.warnv("payment.refund.error charge={0} attempt={1} error={2}", charge.getId(), attempt.number(),
                    exception.getClass().getSimpleName());
            return null;
        }
        if (result != null && result.accepted()) {
            charge.markRefunded(now);
            Log.infov("payment.charge.refunded charge={0} amount={1} {2}", charge.getId(), request.amount(),
                    request.currency());
        } else if (result != null && result.waiting()) {
            charge.keepRefundWaiting(refundMaxAttempts);
        } else {
            Log.warnv("payment.refund.rejected charge={0} attempt={1} detail={2}", charge.getId(), attempt.number(),
                    result == null ? "-" : result.detail());
        }
        return result;
    }

    PaidServicePort service(ChargePurpose purpose) {
        for (PaidServicePort service : services) {
            if (service.purpose() == purpose) {
                return service;
            }
        }
        throw new IllegalStateException("No service handles " + purpose);
    }

    public static ChargeSnapshot snapshot(Charge charge) {
        return new ChargeSnapshot(charge.getId(), charge.getPurpose(), charge.getReferenceId(), charge.getStatus().name(),
                charge.getAmount(), charge.getCurrency(),
                charge.getStatus() == ChargeStatus.PENDING ? charge.getCheckoutUrl() : null, charge.getExpiresAt());
    }
}
