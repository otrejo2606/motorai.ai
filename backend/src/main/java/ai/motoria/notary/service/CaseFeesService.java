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

    /** Opens (or returns the open) checkout of the caller's share. */
    public ChargeSnapshot checkout(TransferRequest transfer, TransferParty party, UUID payerId) {
        if (transfer.getStatus() != TransferStatus.FEES_PENDING || transfer.getFeesPaidAt() != null) {
            throw new InvalidStateException(TransferErrorCodes.TRANSFER_FEES_PENDING,
                    "The expenses are paid once both parties accepted the draft");
        }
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
        open.ifPresent(TransferFeeCharge::closeUnpaid);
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

    /** The notary records a payment made outside Motoria (transfer to the notary's account, for instance). */
    public void recordOffline(TransferRequest transfer, String reference, String actor) {
        transfer.feesSettled("OFFLINE", reference, Instant.now());
        feeChargeRepository.listByTransfer(transfer.getId()).forEach(TransferFeeCharge::closeUnpaid);
        eventLog.record(transfer, actor, CaseAccess.NOTARY, CaseAction.FEES_PAID, "Pago registrado por la notaría");
        notifier.parties(transfer, "Gastos del traspaso pagados",
                "La notaría registró el pago de los gastos de " + CaseNotifier.label(transfer)
                        + ". El siguiente paso es la cita para firmar la escritura.");
    }

    /** A cancelled file gives back what was paid online (the payment module retries until the provider accepts). */
    public void refundOnCancel(TransferRequest transfer, String actor, String role) {
        for (TransferFeeCharge charge : feeChargeRepository.listByTransfer(transfer.getId())) {
            if (TransferFeeCharge.PAID.equals(charge.getStatus()) && charge.getChargeId() != null) {
                chargePort.refundPaid(charge.getChargeId(), "Traspaso cancelado");
            }
            charge.closeUnpaid();
        }
        eventLog.record(transfer, actor, role, CaseAction.CANCELLED, transfer.getCancellationReason());
    }

    @Override
    public ChargePurpose purpose() {
        return ChargePurpose.NOTARY_FEES;
    }

    @Override
    public boolean onPaid(UUID referenceId, UUID chargeId) {
        Optional<TransferFeeCharge> found = feeChargeRepository.findByIdOptional(referenceId);
        if (found.isEmpty()) {
            return false;
        }
        TransferFeeCharge feeCharge = found.get();
        TransferRequest transfer = transferRepository.findByIdOptional(feeCharge.getTransferId()).orElse(null);
        if (transfer == null || transfer.getStatus() != TransferStatus.FEES_PENDING || transfer.getFeesPaidAt() != null
                || !chargeId.equals(feeCharge.getChargeId())) {
            Log.infov("notary.fees.paid-late fee={0}", referenceId);
            return false;
        }
        Instant now = Instant.now();
        feeCharge.paid(now);
        eventLog.record(transfer, "motoria", "SYSTEM", CaseAction.FEES_PAID,
                "Pago en línea de la parte " + (feeCharge.getParty() == TransferParty.BUYER ? "compradora" : "vendedora"));
        TransferCostQuote quote = quote(transfer);
        Map<TransferParty, BigDecimal> shares = quote == null ? Map.of() : shares(transfer.getCostPayer(), quote.total());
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
