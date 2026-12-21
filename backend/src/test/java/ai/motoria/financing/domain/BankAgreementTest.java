package ai.motoria.financing.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-estudio-crediticio D12: the floor of the fee per request, the ranges and when the agreement pays. */
class BankAgreementTest {

    private static final BigDecimal FLOOR = new BigDecimal("20");

    static BankAgreement.Terms terms(RemunerationMode mode, String fee, String leasingPct, Instant signedAt) {
        return new BankAgreement.Terms(mode, new BigDecimal(fee), new BigDecimal("0.85"), new BigDecimal(leasingPct),
                new BigDecimal("100"), new BigDecimal("500"), 30, 7, LocalDate.of(2026, 1, 1), null, signedAt, true,
                "CONV-1", null);
    }

    @Test
    void theFeePerRequestCannotGoBelowTheFloor() {
        assertDoesNotThrow(() -> BankAgreement.create(UUID.randomUUID(),
                terms(RemunerationMode.PER_REQUEST, "20", "1", null), FLOOR), "exactly on the floor");
        assertThrows(IllegalArgumentException.class, () -> BankAgreement.create(UUID.randomUUID(),
                terms(RemunerationMode.PER_REQUEST, "19.99", "1", null), FLOOR));
        assertDoesNotThrow(() -> BankAgreement.create(UUID.randomUUID(),
                terms(RemunerationMode.PER_REQUEST, "30", "1", null), FLOOR), "the opening fee");
    }

    @Test
    void leasingBetweenZeroSeventyFiveAndOnePercent() {
        assertDoesNotThrow(() -> BankAgreement.create(UUID.randomUUID(),
                terms(RemunerationMode.PER_DISBURSEMENT, "25", "0.75", null), FLOOR));
        assertThrows(IllegalArgumentException.class, () -> BankAgreement.create(UUID.randomUUID(),
                terms(RemunerationMode.PER_DISBURSEMENT, "25", "0.74", null), FLOOR));
        assertThrows(IllegalArgumentException.class, () -> BankAgreement.create(UUID.randomUUID(),
                terms(RemunerationMode.PER_DISBURSEMENT, "25", "1.01", null), FLOOR));
    }

    @Test
    void oneModeIsRequired() {
        assertThrows(IllegalArgumentException.class, () -> BankAgreement.create(UUID.randomUUID(),
                terms(null, "25", "1", null), FLOOR));
    }

    @Test
    void itPaysOnlySignedActiveAndInItsDates() {
        BankAgreement unsigned = BankAgreement.create(UUID.randomUUID(),
                terms(RemunerationMode.PER_REQUEST, "25", "1", null), FLOOR);
        assertFalse(unsigned.payableAt(Instant.parse("2026-06-01T12:00:00Z")));
        BankAgreement signed = BankAgreement.create(UUID.randomUUID(),
                terms(RemunerationMode.PER_REQUEST, "25", "1", Instant.parse("2025-12-20T00:00:00Z")), FLOOR);
        assertTrue(signed.payableAt(Instant.parse("2026-06-01T12:00:00Z")));
        assertFalse(signed.payableAt(Instant.parse("2025-12-31T12:00:00Z")), "before it starts");
    }
}
