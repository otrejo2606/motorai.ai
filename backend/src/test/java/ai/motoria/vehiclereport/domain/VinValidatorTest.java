package ai.motoria.vehiclereport.domain;

import ai.motoria.vehiclereport.domain.VinValidator.Validity;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** add-informe-vehiculo: 17 characters, the VIN alphabet and the check digit of the 9th position. */
class VinValidatorTest {

    @Test
    void aVinWithACorrectCheckDigitIsValid() {
        assertEquals(Validity.VALID, VinValidator.validate("1HGCM82633A004352"));
        // The textbook example whose check digit is the letter X.
        assertEquals(Validity.VALID, VinValidator.validate("1M8GDM9AXKP042788"));
        assertEquals(Validity.VALID, VinValidator.validate("11111111111111111"));
    }

    @Test
    void aWrongCheckDigitIsNotAnErrorOfFormat() {
        // Built for another market (or mistyped): 17 valid characters, the 9th is not the check digit.
        assertEquals(Validity.CHECK_DIGIT_MISMATCH, VinValidator.validate("JTDBR32E720123456"));
        assertEquals(Validity.CHECK_DIGIT_MISMATCH, VinValidator.validate("1HGCM82633A004353"));
    }

    @Test
    void shortChassisNumbersAndForbiddenLettersAreNotStandard() {
        assertEquals(Validity.NOT_STANDARD, VinValidator.validate("NZE1213456789"));
        assertEquals(Validity.NOT_STANDARD, VinValidator.validate(null));
        assertEquals(Validity.NOT_STANDARD, VinValidator.validate(""));
        // I, O and Q never appear in a VIN.
        assertEquals(Validity.NOT_STANDARD, VinValidator.validate("1HGCM82633A00435O"));
        assertEquals(Validity.NOT_STANDARD, VinValidator.validate("1HGCM82633A00435?"));
        assertEquals(Validity.NOT_STANDARD, VinValidator.validate("1HGCM82633A0043521"));
    }

    @Test
    void normalizeDropsSeparatorsAndUpperCases() {
        assertEquals("1HGCM82633A004352", VinValidator.normalize(" 1hgcm-82633 a004352 "));
        assertNull(VinValidator.normalize("  "));
        assertNull(VinValidator.normalize(null));
    }

    @Test
    void theMaskOnlyKeepsTheManufacturerPrefix() {
        assertEquals("1HG**************", VinValidator.mask("1HGCM82633A004352"));
        assertNull(VinValidator.mask("ABC"));
        assertNull(VinValidator.mask(null));
    }
}
