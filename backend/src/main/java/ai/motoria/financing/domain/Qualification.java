package ai.motoria.financing.domain;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Whether a prequalification request is a qualified lead (add-estudio-crediticio D9, Plan maestro «Control de
 * atribución»): it is complete (vehicle, amount to finance and term), carries the capacity analysis of the buyer's
 * budget, a verified identity (level 2), the authorization to send it to and be consulted by financial entities and a
 * valid Costa Rican phone; and it is not a duplicate (same buyer, same car, same bank within the window). The down
 * payment is NOT a requirement: a request without one still counts (the product's own minimum, if any, is checked before
 * sending). A documented prior contact is marked later by the bank. Pure: the service gathers the facts.
 */
public final class Qualification {

    public static final int REQUIRED_IDENTITY_RANK = 2;

    /** Facts about a request at the moment it is sent. */
    public record Facts(UUID listingId, BigDecimal loanAmount, CapacityResult capacity, Integer termMonths,
                        int identityRank, boolean bankConsent, String phone, boolean duplicateInWindow) {
    }

    private Qualification() {
    }

    public static List<QualificationReason> evaluate(Facts facts) {
        List<QualificationReason> reasons = new ArrayList<>();
        if (facts.listingId() == null) {
            reasons.add(QualificationReason.MISSING_VEHICLE);
        }
        if (facts.loanAmount() == null || facts.loanAmount().signum() <= 0) {
            reasons.add(QualificationReason.MISSING_AMOUNT);
        }
        if (facts.termMonths() == null || facts.termMonths() <= 0) {
            reasons.add(QualificationReason.MISSING_TERM);
        }
        if (facts.capacity() == null) {
            reasons.add(QualificationReason.MISSING_CAPACITY);
        }
        if (facts.identityRank() < REQUIRED_IDENTITY_RANK) {
            reasons.add(QualificationReason.IDENTITY_NOT_VERIFIED);
        }
        if (!facts.bankConsent()) {
            reasons.add(QualificationReason.NO_BANK_CONSENT);
        }
        if (!CostaRicaPhone.isValid(facts.phone())) {
            reasons.add(QualificationReason.INVALID_PHONE);
        }
        if (facts.duplicateInWindow()) {
            reasons.add(QualificationReason.DUPLICATE);
        }
        return reasons;
    }

    static String join(List<QualificationReason> reasons) {
        return reasons == null || reasons.isEmpty() ? null
                : reasons.stream().map(Enum::name).distinct().collect(Collectors.joining(","));
    }

    static List<QualificationReason> split(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return Arrays.stream(value.split(",")).map(String::trim).filter(text -> !text.isEmpty())
                .map(QualificationReason::valueOf).toList();
    }
}
