package ai.motoria.financing.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-estudio-crediticio D9: what makes a request a qualified lead, and the exclusions. */
class QualificationTest {

    private static Qualification.Facts complete() {
        return new Qualification.Facts(UUID.randomUUID(), new BigDecimal("8000000"), CapacityResult.FITS, 60, 2,
                true, "+506 8777-6655", false);
    }

    @Test
    void aCompleteRequestIsQualified() {
        assertEquals(List.of(), Qualification.evaluate(complete()));
    }

    @Test
    void everyMissingPieceIsAReason() {
        List<QualificationReason> reasons = Qualification.evaluate(new Qualification.Facts(null, BigDecimal.ZERO,
                null, 0, 1, false, null, false));
        assertEquals(List.of(QualificationReason.MISSING_VEHICLE, QualificationReason.MISSING_AMOUNT,
                QualificationReason.MISSING_TERM, QualificationReason.MISSING_CAPACITY,
                QualificationReason.IDENTITY_NOT_VERIFIED, QualificationReason.NO_BANK_CONSENT,
                QualificationReason.INVALID_PHONE), reasons);
    }

    @Test
    void theDownPaymentIsNotARequirement() {
        // A complete request with the capacity analysis and the authorization counts even without a down payment, and
        // whatever the capacity says (it informs the bank; it does not approve nor decline).
        for (CapacityResult capacity : CapacityResult.values()) {
            Qualification.Facts facts = complete();
            assertEquals(List.of(), Qualification.evaluate(new Qualification.Facts(facts.listingId(),
                    facts.loanAmount(), capacity, 60, 2, true, facts.phone(), false)));
        }
    }

    @Test
    void aDuplicateInTheWindowIsExcluded() {
        Qualification.Facts facts = complete();
        List<QualificationReason> reasons = Qualification.evaluate(new Qualification.Facts(facts.listingId(),
                facts.loanAmount(), facts.capacity(), facts.termMonths(), 3, true, facts.phone(), true));
        assertEquals(List.of(QualificationReason.DUPLICATE), reasons);
    }

    @Test
    void identityLevelTwoIsTheMinimum() {
        Qualification.Facts facts = complete();
        assertEquals(List.of(QualificationReason.IDENTITY_NOT_VERIFIED), Qualification.evaluate(new Qualification.Facts(
                facts.listingId(), facts.loanAmount(), facts.capacity(), 60, 1, true, facts.phone(), false)));
    }

    @Test
    void costaRicanPhones() {
        assertTrue(CostaRicaPhone.isValid("88880000"));
        assertTrue(CostaRicaPhone.isValid("+50622220000"));
        assertTrue(CostaRicaPhone.isValid("506 6123-4567"));
        assertTrue(CostaRicaPhone.isValid("(506) 7123 4567"));
        assertTrue(CostaRicaPhone.isValid("4000-1234"));
        assertFalse(CostaRicaPhone.isValid(null));
        assertFalse(CostaRicaPhone.isValid(" "));
        assertFalse(CostaRicaPhone.isValid("1234567"), "seven digits");
        assertFalse(CostaRicaPhone.isValid("38880000"), "no Costa Rican number starts with 3");
        assertFalse(CostaRicaPhone.isValid("90012345"), "900 numbers do not qualify");
        assertFalse(CostaRicaPhone.isValid("+1 305 555 0100"), "another country");
        assertFalse(CostaRicaPhone.isValid("8888-000a"), "letters");
        assertFalse(CostaRicaPhone.isValid("8008001234"), "800 numbers have ten digits");
    }

    @Test
    void reasonsRoundTrip() {
        List<QualificationReason> reasons = List.of(QualificationReason.DUPLICATE, QualificationReason.INVALID_PHONE);
        assertEquals(reasons, Qualification.split(Qualification.join(reasons)));
        assertEquals(List.of(), Qualification.split(null));
    }
}
