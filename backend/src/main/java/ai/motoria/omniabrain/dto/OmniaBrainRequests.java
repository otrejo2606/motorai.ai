package ai.motoria.omniabrain.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Operator actions of the backoffice page «Integración OmniaBrain». */
public final class OmniaBrainRequests {

    private OmniaBrainRequests() {
    }

    /**
     * Manual mode: payment received outside Motoria; the reference of that payment (bank transfer, SINPE, voucher) is
     * required so the operator's action can be reconciled; the electronic invoice key and link if OmniaBrain issued it.
     */
    public record MarkChargePaid(@NotBlank @Size(max = 120) String paymentReference, @Size(max = 60) String invoiceKey,
                                 @Size(max = 1000) String invoiceUrl, @Size(max = 300) String note) {
    }

    /** Manual mode: refund made in OmniaBrain, with its credit note. */
    public record MarkChargeRefunded(@Size(max = 60) String creditNoteKey, @Size(max = 1000) String creditNoteUrl) {
    }

    public record SetContract(@NotBlank @Size(max = 120) String contractRef,
                              @NotNull @Pattern(regexp = "ACTIVE|SUSPENDED|ENDED") String status,
                              @Size(max = 60) String plan, @Min(0) Integer maxListings, Instant periodEnd) {
    }

    public record SimulateCharge(@NotNull UUID chargeId, boolean paid) {
    }

    public record SimulateTicket(@NotBlank @Size(max = 40) String caseReference, @NotBlank @Size(max = 30) String status,
                                 @Size(max = 1000) String note, @Size(max = 200) String clause,
                                 BigDecimal authorizedAmount, BigDecimal deductible, @Size(max = 160) String workshop,
                                 @Size(max = 1000) String preexistingAuthorization) {
    }

    public record SimulateReconciliation(@NotNull UUID reconciliationId, @Size(max = 300) String note) {
    }
}
