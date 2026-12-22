package ai.motoria.notary.service;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.domain.TransferCostPayer;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.DependencyUnavailableException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.port.ChargePort;
import ai.motoria.common.port.ChargeRequest;
import ai.motoria.common.port.ChargeSnapshot;
import ai.motoria.common.port.PaidServicePort;
import ai.motoria.common.port.TransferCostPort;
import ai.motoria.common.port.TransferCostPort.TransferCostQuote;
import ai.motoria.notary.domain.CaseAction;
import ai.motoria.notary.domain.TransferFeeCharge;
import ai.motoria.notary.domain.TransferParty;
import ai.motoria.notary.domain.TransferRequest;
import ai.motoria.notary.domain.TransferStatus;
import ai.motoria.notary.exception.TransferErrorCodes;
import ai.motoria.notary.repository.TransferFeeChargeRepository;
import ai.motoria.notary.repository.TransferRequestRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Expenses of the transfer (add-modulo-notarios D7): the quote of the file, each payer's share (the file's payer,
 * buyer by default as the listing says; SPLIT halves), the online charge through the payment module once both parties
 * accepted, and the payment the notary records when it was made outside Motoria. Implements {@link PaidServicePort} for
 * the purpose NOTARY_FEES.
 */
@ApplicationScoped
public class CaseFeesService implements PaidServicePort {

    public static final String CURRENCY = "CRC";

    @Inject
    TransferCostPort transferCostPort;

    @Inject
    TransferFeeChargeRepository feeChargeRepository;

    @Inject
    TransferRequestRepository transferRepository;

    @Inject
    ChargePort chargePort;

    @Inject
    CaseEventLog eventLog;

    @Inject
    CaseNotifier notifier;

    public TransferCostQuote quote(TransferRequest transfer) {
        BigDecimal price = transfer.priceForDeed();
        if (price == null || !"CRC".equals(Optional.ofNullable(transfer.getListingCurrency()).orElse("CRC"))
                && transfer.getAgreedPrice() == null) {
            // A USD listing needs the agreed price in colones from the notary before quoting.
            price = transfer.getAgreedPrice();
        }
        if (price == null) {
            return null;
        }
        return transferCostPort.quote(transfer.getCountryCode(), price, transfer.getFiscalValue(),
                transfer.getFeeOverride());
    }

    /** What each party pays: the payer of the file, or half each (the buyer takes the odd colón). */
    public static Map<TransferParty, BigDecimal> shares(TransferCostPayer payer, BigDecimal total) {
        Map<TransferParty, BigDecimal> shares = new LinkedHashMap<>();
        if (total == null || total.signum() <= 0) {
            return shares;
        }
        if (payer == TransferCostPayer.SPLIT) {
            BigDecimal seller = total.divide(BigDecimal.valueOf(2), 0, RoundingMode.DOWN);
            shares.put(TransferParty.BUYER, total.subtract(seller));
            shares.put(TransferParty.SELLER, seller);
        } else if (payer == TransferCostPayer.SELLER) {
            shares.put(TransferParty.SELLER, total);
        } else {
            shares.put(TransferParty.BUYER, total);
        }
        return shares;
    }

    public List<TransferFeeCharge> charges(TransferRequest transfer) {
        return feeChargeRepository.listByTransfer(transfer.getId());
    }

    /** A share being paid (open checkout) or paid: the amounts of the file can no longer change. */
    public boolean hasOpenOrPaidCharge(TransferRequest transfer) {
        return feeChargeRepository.listByTransfer(transfer.getId()).stream()
                .anyMatch(charge -> TransferFeeCharge.PENDING.equals(charge.getStatus())
                        || TransferFeeCharge.PAID.equals(charge.getStatus()));
    }

    /** Opens (or returns the open) checkout of the caller's share. The caller holds the lock of the file. */
    public ChargeSnapshot checkout(TransferRequest transfer, TransferParty party, UUID payerId) {
        if (transfer.getStatus() != TransferStatus.FEES_PENDING || transfer.getFeesPaidAt() != null) {
            throw new InvalidStateException(TransferErrorCodes.TRANSFER_FEES_PENDING,
                    "The expenses are paid once both parties accepted the draft");
        }
        requireFeesReviewed(transfer);
        TransferCostQuote quote = quote(transfer);
        BigDecimal share = quote == null ? null : shares(transfer.getCostPayer(), quote.total()).get(party);
        if (share == null) {
            throw new BusinessRuleException(TransferErrorCodes.CASE_NOT_PAYER, "The other party pays the expenses");
        }
        boolean alreadyPaid = feeChargeRepository.listByTransfer(transfer.getId()).stream()
                .anyMatch(charge -> charge.getParty() == party && TransferFeeCharge.PAID.equals(charge.getStatus()));
        if (alreadyPaid) {
            throw new InvalidStateException(TransferErrorCodes.TRANSFER_FEES_ALREADY_PAID, "Your share is paid");
        }
        Optional<TransferFeeCharge> open = feeChargeRepository.findPending(transfer.getId(), party);
        if (open.isPresent() && open.get().getChargeId() != null && open.get().getAmount().compareTo(share) == 0) {
            Optional<ChargeSnapshot> existing = chargePort.find(open.get().getChargeId())
                    .filter(charge -> "PENDING".equals(charge.status()) && charge.checkoutUrl() != null);
            if (existing.isPresent()) {
                return existing.get();
            }
        }
        open.ifPresent(this::close);
        if (!chargePort.available()) {
            throw new DependencyUnavailableException(TransferErrorCodes.CASE_PAYMENT_UNAVAILABLE,
                    "Online payment is not available; the notary can record a payment made by other means");
        }
        TransferFeeCharge feeCharge = TransferFeeCharge.open(transfer.getId(), party, share, CURRENCY);
        feeChargeRepository.persist(feeCharge);
        ChargeSnapshot charge = chargePort.open(new ChargeRequest(ChargePurpose.NOTARY_FEES, feeCharge.getId(), payerId,
                share, CURRENCY, "Gastos del traspaso " + transfer.getCaseNumber()));
        feeCharge.linkCharge(charge.id());
        eventLog.record(transfer, payerId.toString(), party.name(), CaseAction.FEES_CHECKOUT_OPENED, null);
        return charge;
    }

    /** Fees outside the range of the tariff are paid only once the backoffice approved them. */
    static void requireFeesReviewed(TransferRequest transfer) {
        if (transfer.feesAwaitReview()) {
            throw new InvalidStateException(TransferErrorCodes.CASE_FEES_UNDER_REVIEW,
                    "The fees agreed by the notary wait for Motoria's review");
        }
    }

    /** Closes a share that was not paid and stops its charge from taking a payment (a late one is refunded). */
    void close(TransferFeeCharge feeCharge) {
        if (feeCharge.closeUnpaid() && feeCharge.getChargeId() != null) {
            chargePort.closePending(feeCharge.getChargeId());
        }
    }

    /** The notary records a payment made outside Motoria (transfer to the notary's account, for instance). */
    public void recordOffline(TransferRequest transfer, String reference, String actor) {
        requireFeesReviewed(transfer);
        transfer.feesSettled("OFFLINE", reference, Instant.now());
        feeChargeRepository.listByTransfer(transfer.getId()).forEach(this::close);
        eventLog.record(transfer, actor, CaseAccess.NOTARY, CaseAction.FEES_PAID, "Pago registrado por la notaría");
        notifier.parties(transfer, "Gastos del traspaso pagados",
                "La notaría registró el pago de los gastos de " + CaseNotifier.label(transfer)
                        + ". El siguiente paso es la cita para firmar la escritura.");
    }

    /**
     * A cancelled file gives back what was paid online (the payment module retries until the provider accepts), by
     * stage:
     * <ul>
     *     <li>before the notary sent a draft to the parties: everything;</li>
     *     <li>after: the registry fees, stamps and transfer tax go back now; the notary fees (and their VAT) are held
     *     (HELD) until the backoffice decides whether the notary keeps them for the work done or they go back.</li>
     * </ul>
     * The caller holds the lock of the file.
     */
    public void refundOnCancel(TransferRequest transfer, String actor, String role) {
        boolean draftSent = transfer.getReviewVersion() != null;
        TransferCostQuote quote = draftSent ? quote(transfer) : null;
        int held = 0;
        for (TransferFeeCharge charge : feeChargeRepository.listByTransfer(transfer.getId())) {
            if (TransferFeeCharge.PAID.equals(charge.getStatus()) && charge.getChargeId() != null) {
                BigDecimal retained = draftSent ? retainedOf(charge.getAmount(), quote) : BigDecimal.ZERO;
                BigDecimal back = charge.getAmount().subtract(retained);
                if (retained.signum() > 0) {
                    if (back.signum() > 0) {
                        chargePort.refundPaid(charge.getChargeId(), back,
                                "Traspaso cancelado: registro, timbres e impuesto");
                    }
                    charge.hold(retained, "Honorarios notariales retenidos: el borrador ya se había enviado");
                    held++;
                } else {
                    chargePort.refundPaid(charge.getChargeId(), "Traspaso cancelado");
                    charge.refunded();
                }
            } else {
                close(charge);
            }
        }
        eventLog.record(transfer, actor, role, CaseAction.CANCELLED, transfer.getCancellationReason());
        if (held > 0) {
            eventLog.record(transfer, "motoria", "SYSTEM", CaseAction.FEES_HELD,
                    "Honorarios notariales retenidos para decisión de Motoria");
        }
    }

    /**
     * The part of a paid share that is the notary's fees and their VAT, in proportion to the share; the whole share when
     * the expenses cannot be computed (the backoffice decides it all).
     */
    static BigDecimal retainedOf(BigDecimal share, TransferCostQuote quote) {
        if (quote == null || quote.total() == null || quote.total().signum() <= 0 || quote.notaryFees() == null) {
            return share;
        }
        BigDecimal notary = quote.notaryFees().add(quote.vat() == null ? BigDecimal.ZERO : quote.vat());
        BigDecimal part = share.multiply(notary).divide(quote.total(), 2, RoundingMode.HALF_UP);
        return part.min(share).max(BigDecimal.ZERO);
    }

    /**
     * Backoffice decision on the notary fees held by a cancelled file: the notary keeps them (work done) or they go back
     * to the payer.
     */
    public TransferFeeCharge decideHeld(TransferRequest transfer, UUID feeChargeId, boolean toNotary, String note,
                                        String actor) {
        TransferFeeCharge charge = feeChargeRepository.findForUpdate(feeChargeId)
                .filter(found -> found.getTransferId().equals(transfer.getId()))
                .filter(found -> TransferFeeCharge.HELD.equals(found.getStatus()))
                .orElseThrow(() -> new InvalidStateException(TransferErrorCodes.CASE_FEES_NOT_HELD,
                        "Nothing is held for this share"));
        if (note == null || note.isBlank()) {
            throw new ai.motoria.common.exception.InvalidRequestException(TransferErrorCodes.TRANSFER_REASON_REQUIRED,
                    "The decision needs a reason");
        }
        if (!toNotary) {
            chargePort.refundPaid(charge.getChargeId(), charge.getRetainedAmount(),
                    "Honorarios notariales devueltos: " + note.strip());
        }
        charge.decideRetention(toNotary, note.strip(), actor, Instant.now());
        eventLog.record(transfer, actor, CaseAccess.MOTORIA, CaseAction.FEES_RETENTION_DECIDED,
                (toNotary ? "Honorarios para la notaría: " : "Honorarios devueltos: ") + note.strip());
        return charge;
    }

    @Override
    public ChargePurpose purpose() {
        return ChargePurpose.NOTARY_FEES;
    }

    /**
     * Only a PENDING share whose amount is the share of the expenses in force is taken; anything else (late, already
     * paid, cancelled file, amounts changed) answers false and the payment module refunds it. The file and the share
     * are locked, so a cancellation or a second payment waits for this one.
     */
    @Override
    public boolean onPaid(UUID referenceId, UUID chargeId) {
        Optional<TransferFeeCharge> found = feeChargeRepository.findByIdOptional(referenceId);
        if (found.isEmpty()) {
            return false;
        }
        // The file first, then the share: the order every path of the file follows.
        TransferRequest transfer = transferRepository.findForUpdate(found.get().getTransferId()).orElse(null);
        TransferFeeCharge feeCharge = transfer == null ? null : found.get();
        if (feeCharge != null) {
            feeChargeRepository.lockForUpdate(feeCharge);
        }
        if (transfer == null || feeCharge == null || transfer.getStatus() != TransferStatus.FEES_PENDING
                || transfer.getFeesPaidAt() != null || transfer.feesAwaitReview()
                || !chargeId.equals(feeCharge.getChargeId())
                || !TransferFeeCharge.PENDING.equals(feeCharge.getStatus())) {
            Log.infov("notary.fees.paid-late fee={0}", referenceId);
            if (feeCharge != null) {
                feeCharge.closeUnpaid();
            }
            return false;
        }
        TransferCostQuote quote = quote(transfer);
        Map<TransferParty, BigDecimal> shares = quote == null ? Map.of() : shares(transfer.getCostPayer(), quote.total());
        BigDecimal due = shares.get(feeCharge.getParty());
        if (due == null || due.compareTo(feeCharge.getAmount()) != 0) {
            Log.infov("notary.fees.amount-changed fee={0}", referenceId);
            feeCharge.closeUnpaid();
            return false;
        }
        Instant now = Instant.now();
        feeCharge.paid(now);
        eventLog.record(transfer, "motoria", "SYSTEM", CaseAction.FEES_PAID,
                "Pago en línea de la parte " + (feeCharge.getParty() == TransferParty.BUYER ? "compradora" : "vendedora"));
        boolean allPaid = shares.keySet().stream().allMatch(party -> feeChargeRepository.listByTransfer(transfer.getId())
                .stream().anyMatch(charge -> charge.getParty() == party
                        && TransferFeeCharge.PAID.equals(charge.getStatus())));
        if (allPaid) {
            transfer.feesSettled("ONLINE", null, now);
            notifier.parties(transfer, "Gastos del traspaso pagados",
                    "Recibimos el pago de los gastos de " + CaseNotifier.label(transfer)
                            + ". La notaría le propondrá la cita para firmar la escritura.");
            notifier.notary(transfer, "Gastos pagados " + transfer.getCaseNumber(),
                    "Las partes pagaron los gastos del traspaso. Puede agendar la firma de la escritura.");
        }
        return true;
    }

    @Override
    public void onUnpaid(UUID referenceId, UUID chargeId) {
        feeChargeRepository.findByIdOptional(referenceId).ifPresent(TransferFeeCharge::closeUnpaid);
    }
}
