package ai.motoria.garage.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-mi-garaje: plate rule, minimum data, and a declared insurance is never «vigente». */
class GarageCarTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 21);

    @Test
    void thePlateFollowsTheRuleOfTheVerificationOrders() {
        assertEquals("BCD123", GaragePlate.normalize(" bcd 123 "));
        assertEquals("CL-123456", GaragePlate.normalize("cl-123456"));
        assertEquals("CL123456", GaragePlate.key("cl-123456"));
        assertTrue(GaragePlate.isValid("BCD123"));
        assertFalse(GaragePlate.isValid("AB"));
        assertFalse(GaragePlate.isValid("ABCDEF"));
        assertEquals(12, GaragePlate.normalize("ABCDEFGHIJ123456").length());
    }

    @Test
    void registersWithTheMinimumData() {
        GarageCar car = GarageCar.register(UUID.randomUUID(), "CR", "bcd-123");
        car.describe("TOYOTA", "TOYOTA.COROLLA", "Toyota", "Corolla", 2019, "  ", 85000, 2027);
        assertEquals("BCD-123", car.getPlate());
        assertEquals("BCD123", car.getPlateKey());
        assertNull(car.getNickname());
        assertEquals("Toyota Corolla BCD-123", car.label());
        car.describe(null, "TOYOTA.COROLLA", "Toyota", "Corolla", 2019, "El blanco", null, 2027);
        assertNull(car.getModelCode(), "a model code needs its make");
        assertEquals("El blanco (BCD-123)", car.label());
        assertThrows(IllegalArgumentException.class,
                () -> car.describe(null, null, "Toyota", "Corolla", 1900, null, null, 2027));
        assertThrows(IllegalArgumentException.class,
                () -> car.describe(null, null, "Toyota", "Corolla", 2019, null, -1, 2027));
        assertThrows(IllegalArgumentException.class, () -> car.changePlate("XX"));
        assertFalse(car.changePlate("BCD123 "), "the same plate written otherwise is not a change of key");
    }

    @Test
    void aDeclaredDateIsNeverCurrentAndAnyChangeGoesBackToDeclared() {
        GarageCar car = GarageCar.register(UUID.randomUUID(), "CR", "BCD123");
        car.declareInsurance(TODAY.plusDays(25), "Aseguradora Demo (ficticia)");
        assertEquals(InsuranceStatus.DECLARED, car.getInsuranceStatus());
        assertFalse(car.insuranceCurrent(TODAY));

        car.verifyInsurance("POL-1", TODAY.minusMonths(11), TODAY.plusDays(25), null, "analyst", Instant.now());
        assertEquals(InsuranceStatus.VERIFIED, car.getInsuranceStatus());
        assertTrue(car.insuranceCurrent(TODAY));
        assertFalse(car.insuranceCurrent(TODAY.plusDays(26)), "an expired policy is not current");
        assertEquals("Aseguradora Demo (ficticia)", car.getInsurer());

        car.declareInsurance(TODAY.plusDays(30), null);
        assertEquals(InsuranceStatus.DECLARED, car.getInsuranceStatus());
        assertNull(car.getPolicyNumber());
        assertNull(car.getInsuranceVerifiedAt());

        car.clearInsurance();
        assertNull(car.getInsuranceStatus());
        assertNull(car.getInsuranceExpiresOn());
    }

    @Test
    void aVerifiedPolicyNeedsItsNumberAndDatesInOrder() {
        GarageCar car = GarageCar.register(UUID.randomUUID(), "CR", "BCD123");
        assertThrows(IllegalArgumentException.class,
                () -> car.verifyInsurance(" ", TODAY, TODAY.plusYears(1), null, "analyst", Instant.now()));
        assertThrows(IllegalArgumentException.class,
                () -> car.verifyInsurance("POL-1", TODAY, TODAY, null, "analyst", Instant.now()));
        assertNull(car.getInsuranceStatus());
    }

    @Test
    void theConsentKeepsItsVersionAndCanBeWithdrawn() {
        ReminderConsent consent = ReminderConsent.of(UUID.randomUUID());
        assertThrows(IllegalArgumentException.class, () -> consent.grant(" ", Instant.now()));
        Instant accepted = Instant.parse("2026-12-01T12:00:00Z");
        consent.grant("2026-12", accepted);
        assertTrue(consent.isGranted());
        assertEquals("2026-12", consent.getTextVersion());
        assertEquals(accepted, consent.getAcceptedAt());
        consent.withdraw(accepted.plusSeconds(60));
        assertFalse(consent.isGranted());
        assertEquals(accepted.plusSeconds(60), consent.getWithdrawnAt());
    }

    @Test
    void theTireSizeIsKeptInItsCanonicalForm() {
        GarageCar car = GarageCar.register(UUID.randomUUID(), "CR", "BKL482");
        car.changeTireSize("225/55 r18");
        assertEquals("225/55R18", car.getTireSize());
        assertThrows(IllegalArgumentException.class, () -> car.changeTireSize("225/57R18"));
        car.changeTireSize(" ");
        assertNull(car.getTireSize());
    }
}
