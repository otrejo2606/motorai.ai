package ai.motoria.payment.service;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.DependencyUnavailableException;
import ai.motoria.common.exception.InvalidStateException;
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
import ai.motoria.payment.integration.OmniaBrainPaymentGateway;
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

import java.math.BigDecimal;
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
 *       kept, and the refund is retried until the provider accepts it.</li>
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

    @Override
    public boolean available() {
        return gateways.active().isPresent();
    }

    @Override
    @Transactional(Transactional.TxType.MANDATORY)
    public ChargeSnapshot open(ChargeRequest request) {
        PaymentGateway gateway = gateways.active()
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
                    charge.getPurpose(), charge.getPayerId()));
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
        Optional<Charge> found = chargeRepository.lock(event.chargeId());
        ProviderEventOutcome outcome;
        if (found.isEmpty() || !found.get().getProvider().equalsIgnoreCase(provider)) {
            outcome = ProviderEventOutcome.IGNORED;
            Log.warnv("payment.event.unknown_charge provider={0} event={1}", provider, event.eventId());
        } else {
            outcome = apply(found.get(), event, now);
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
                    charge.requireRefund("Reported amount does not match the charge", now);
                    attemptRefund(charge, now);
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
                    attemptRefund(charge, now);
                    return ProviderEventOutcome.SERVICE_UNAVAILABLE_REFUND;
                }
                paidSignal.fire(new ChargePaidSignal(charge.getId(), charge.getPurpose(), charge.getReferenceId(),
                        charge.getPayerId(), charge.getAmount(), charge.getCurrency(), now));
                Log.infov("payment.charge.paid charge={0} purpose={1}", charge.getId(), charge.getPurpose());
                return ProviderEventOutcome.PAID;
            }
            case EXPIRED, FAILED -> {
                charge.requireRefund("Paid after the charge was closed", now);
                attemptRefund(charge, now);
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

    /** Retries the refund of one REFUND_PENDING charge. */
    @Transactional
    public boolean retryRefund(UUID chargeId, Instant now) {
        Charge charge = chargeRepository.lock(chargeId).orElse(null);
        if (charge == null || charge.getStatus() != ChargeStatus.REFUND_PENDING) {
            return false;
        }
        return attemptRefund(charge, now);
    }

    @Override
    @Transactional
    public ChargeSnapshot refundPaid(UUID chargeId, String reason) {
        return snapshot(refund(chargeId, reason));
    }

    @Override
    @Transactional
    public ChargeSnapshot refundPaid(UUID chargeId, BigDecimal amount, String reason) {
        Charge charge = chargeRepository.lock(chargeId)
                .orElseThrow(() -> new NotFoundException(PaymentErrorCodes.PAYMENT_CHARGE_NOT_FOUND, "Charge not found"));
        boolean partlyRefunded = charge.getStatus() == ChargeStatus.REFUNDED && charge.refundable().signum() > 0;
        if (charge.getStatus() != ChargeStatus.PAID && !partlyRefunded) {
            throw new InvalidStateException(PaymentErrorCodes.PAYMENT_CHARGE_INVALID_STATE, "Only a paid charge can be refunded");
        }
        Instant now = Instant.now();
        charge.requireRefund(reason, amount, now);
        attemptRefund(charge, now);
        return snapshot(charge);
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
     * is not called: whatever was delivered stays delivered.
     */
    @Transactional
    public Charge refund(UUID chargeId, String reason) {
        Charge charge = chargeRepository.lock(chargeId)
                .orElseThrow(() -> new NotFoundException(PaymentErrorCodes.PAYMENT_CHARGE_NOT_FOUND, "Charge not found"));
        if (charge.getStatus() != ChargeStatus.PAID) {
            throw new InvalidStateException(PaymentErrorCodes.PAYMENT_CHARGE_INVALID_STATE, "Only a paid charge can be refunded");
        }
        Instant now = Instant.now();
        charge.requireRefund(reason, now);
        attemptRefund(charge, now);
        return charge;
    }

    private boolean attemptRefund(Charge charge, Instant now) {
        Optional<PaymentGateway> gateway = gateways.find(charge.getProvider());
        if (gateway.isEmpty() || charge.getProviderRef() == null) {
            Log.errorv("payment.refund.blocked charge={0} provider={1}", charge.getId(), charge.getProvider());
            return false;
        }
        try {
            PaymentGateway.RefundResult result = gateway.get() instanceof OmniaBrainPaymentGateway omnia
                    ? omnia.refund(charge.getId(), charge.getProviderRef(), charge.currentRefund(), charge.getCurrency())
                    : gateway.get().refund(charge.getProviderRef(), charge.currentRefund(), charge.getCurrency());
            if (result.accepted()) {
                charge.markRefunded(now);
                Log.infov("payment.charge.refunded charge={0} amount={1} {2}", charge.getId(), charge.currentRefund(),
                        charge.getCurrency());
                return true;
            }
            Log.warnv("payment.refund.rejected charge={0} detail={1}", charge.getId(), result.detail());
        } catch (RuntimeException exception) {
            Log.warnv("payment.refund.error charge={0} error={1}", charge.getId(), exception.getClass().getSimpleName());
        }
        return false;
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
