package ai.motoria.listing.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Last digit of the plate (add-busqueda-dinamica, design D6).
 */
class PlateDigitTest {

    @Test
    void shouldTakeTheLastDigitOfTheCommonPlateFormats() {
        assertEquals(7, PlateDigit.lastDigit("BCD127"));
        assertEquals(0, PlateDigit.lastDigit("123450"));
        assertEquals(3, PlateDigit.lastDigit("CL 102343"));
        assertEquals(5, PlateDigit.lastDigit("MOT-445"));
    }

    @Test
    void shouldIgnoreTrailingSpacesAndDashes() {
        assertEquals(9, PlateDigit.lastDigit("ABC 239 "));
        assertEquals(1, PlateDigit.lastDigit("TSJ-1-"));
    }

    @Test
    void shouldBeNullWhenThePlateDoesNotEndInADigit() {
        assertNull(PlateDigit.lastDigit("123ABC"));
        assertNull(PlateDigit.lastDigit(""));
        assertNull(PlateDigit.lastDigit("   "));
        assertNull(PlateDigit.lastDigit(null));
    }

    @Test
    void theListingShouldOnlyAcceptADigitFromZeroToNine() {
        Listing listing = Listing.create(java.util.UUID.randomUUID(), java.util.UUID.randomUUID(), "CR",
                ListingCategory.CAR, "", "", java.math.BigDecimal.TEN, "CRC", 1000);

        listing.applyPlateLastDigit(4);
        assertEquals(4, listing.getPlateLastDigit());
        listing.applyPlateLastDigit(null);
        assertNull(listing.getPlateLastDigit());
        assertThrows(IllegalArgumentException.class, () -> listing.applyPlateLastDigit(10));
    }
}
