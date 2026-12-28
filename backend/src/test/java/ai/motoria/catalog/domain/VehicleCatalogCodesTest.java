package ai.motoria.catalog.domain;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * add-catalogo-vehiculos (design D1): the same cases as VehicleCatalogCodesTest of OMNIA
 * (add-omnia-catalogo-vehiculos-iso), so the codes of Motoria and OMNIA are identical. The accented names are built from
 * code points to keep the source pure ASCII. The vPIC sync runner case of OMNIA is not copied: the vPIC update of
 * Motoria is an owner gate (only the port exists). Written, not run: the owner's CI runs it.
 */
class VehicleCatalogCodesTest {

    private static String text(int... codePoints) {
        return new String(codePoints, 0, codePoints.length);
    }

    @Test
    void codesOfMakeModelAndVersionAreStableAndNormalized() {
        assertEquals("MERCEDES-BENZ", VehicleCatalogCodes.makeCode("Mercedes-Benz"));
        assertEquals("LAND-ROVER", VehicleCatalogCodes.makeCode("  Land  Rover "));
        // Citroen with e diaeresis (0xEB).
        assertEquals("CITROEN", VehicleCatalogCodes.makeCode(text('C', 'i', 't', 'r', 'o', 0xEB, 'n')));
        // Skoda with S caron (0x160), sharp s, AE ligature, L stroke and O stroke: same rule as OMNIA.
        assertEquals("SKODA", VehicleCatalogCodes.makeCode(text(0x160, 'k', 'o', 'd', 'a')));
        assertEquals("STRASSE", VehicleCatalogCodes.slug(text('S', 't', 'r', 'a', 0xDF, 'e')));
        assertEquals("AERO", VehicleCatalogCodes.slug(text(0xC6, 'r', 'o')));
        assertEquals("LODZ", VehicleCatalogCodes.slug(text(0x141, 0xF3, 'd', 0x17A)));
        assertEquals("OSTERGAARD", VehicleCatalogCodes.slug(text(0xD8, 's', 't', 'e', 'r', 'g', 'a', 'a', 'r', 'd')));
        assertEquals("TOYOTA.COROLLA", VehicleCatalogCodes.modelCode("TOYOTA", "Corolla"));
        assertEquals("FORD.F-150", VehicleCatalogCodes.modelCode("FORD", "F-150"));
        assertEquals("BMW.325-325E", VehicleCatalogCodes.modelCode("BMW", "325/325e"));
        assertEquals("TOYOTA.PRIUS-PRIME-PHEV", VehicleCatalogCodes.modelCode("TOYOTA", "Prius Prime (PHEV)"));
        assertEquals("TOYOTA.COROLLA.2024.LE-1-8L-CVT",
                VehicleCatalogCodes.versionCode("TOYOTA.COROLLA", 2024, "LE 1.8L CVT"));
        assertNull(VehicleCatalogCodes.slug("  --  "));
        assertNull(VehicleCatalogCodes.modelCode("TOYOTA", "()"));
        assertNull(VehicleCatalogCodes.versionCode(null, 2024, "LE"));
        // The name changes case or spaces and the code does not.
        assertEquals(VehicleCatalogCodes.modelCode("KIA", "Sportage"),
                VehicleCatalogCodes.modelCode("KIA", " SPORTAGE "));
    }

    @Test
    void slugOfCostaRicanRegistryTexts() {
        // Credid writes the names in upper case, sometimes with accents or extra symbols.
        assertEquals("HYUNDAI.TUCSON", VehicleCatalogCodes.modelCode("HYUNDAI", "TUCSON"));
        assertEquals("NISSAN.X-TRAIL", VehicleCatalogCodes.modelCode("NISSAN", "X TRAIL"));
        assertEquals("NISSAN.X-TRAIL", VehicleCatalogCodes.modelCode("NISSAN", "X-TRAIL"));
        assertEquals("MITSUBISHI.MONTERO-SPORT", VehicleCatalogCodes.modelCode("MITSUBISHI", "Montero  Sport."));
        assertEquals("MERCEDES-BENZ", VehicleCatalogCodes.makeCode("MERCEDES BENZ"));
    }

    @Test
    void vpicTypesBecomeCanonicalTypes() {
        assertEquals("AUTOMOVIL", VehicleCatalogCodes.fromVpicType("Passenger Car"));
        assertEquals("AUTOMOVIL", VehicleCatalogCodes.fromVpicType("Multipurpose Passenger Vehicle (MPV)"));
        assertEquals("CAMION", VehicleCatalogCodes.fromVpicType("Truck"));
        assertEquals("AUTOBUS", VehicleCatalogCodes.fromVpicType("Bus"));
        assertEquals("MOTOCICLETA", VehicleCatalogCodes.fromVpicType("Motorcycle"));
        assertEquals("ESPECIAL", VehicleCatalogCodes.fromVpicType("Incomplete Vehicle"));
        assertEquals("ESPECIAL", VehicleCatalogCodes.fromVpicType("Low Speed Vehicle (LSV)"));
        assertNull(VehicleCatalogCodes.fromVpicType("Trailer"), "trailers are not in the catalog");
        assertEquals(Set.of("AUTOMOVIL", "MOTOCICLETA", "CAMION", "AUTOBUS", "ESPECIAL"),
                VehicleCatalogCodes.VEHICLE_TYPES);
    }

    @Test
    void wmiComesFromTheFirstThreeCharactersAndTheLowVolumeRule() {
        assertEquals(List.of("JTD"), VehicleCatalogCodes.wmiCandidates("JTDBR32E720123456"));
        assertEquals(List.of("1M8"), VehicleCatalogCodes.wmiCandidates("1M8GDM9AXKP042788"));
        // Third character 9 (low-volume manufacturer): WMI of 6 = positions 1-3 plus 12-14, then the one of 3.
        assertEquals(List.of("1S9136", "1S9"), VehicleCatalogCodes.wmiCandidates("1S9AAAAAAAA136AAA"));
        assertEquals(List.of("1S9136", "1S9"), VehicleCatalogCodes.wmiCandidates("1S9136"), "the WMI key sent by the portal");
        assertEquals(List.of("9BW"), VehicleCatalogCodes.wmiCandidates("9BW"), "a prefix of 3 is enough");
        assertEquals(List.of("JTD"), VehicleCatalogCodes.wmiCandidates("jtd-br32"), "upper case, without hyphens");
        assertTrue(VehicleCatalogCodes.wmiCandidates("JT").isEmpty());
        assertTrue(VehicleCatalogCodes.wmiCandidates("JOD").isEmpty(), "O does not exist in a VIN");
        assertTrue(VehicleCatalogCodes.wmiCandidates(null).isEmpty());
    }

    @Test
    void regionComesFromTheFirstCharacter() {
        assertEquals("ASIA", VehicleCatalogCodes.region("JTD"));
        assertEquals("NORTEAMERICA", VehicleCatalogCodes.region("1FT"));
        assertEquals("EUROPA", VehicleCatalogCodes.region("WVW"));
        assertEquals("SUDAMERICA", VehicleCatalogCodes.region("9BW"));
        assertEquals("OCEANIA", VehicleCatalogCodes.region("6MM"));
        assertEquals("AFRICA", VehicleCatalogCodes.region("AAV"));
        assertNull(VehicleCatalogCodes.region(""));
    }

    @Test
    void vinIsValidatedAndTheCheckDigitReported() {
        assertEquals("1M8GDM9AXKP042788", VehicleCatalogCodes.normalizeVin(" 1m8gdm9axkp042788 "));
        assertNull(VehicleCatalogCodes.normalizeVin("1M8GDM9AXKP04278"), "16 characters");
        assertNull(VehicleCatalogCodes.normalizeVin("1M8GDM9AXKP04278I"), "I does not exist in a VIN");
        // Example of 49 CFR 565: the check digit X is right.
        assertEquals(Boolean.TRUE, VehicleCatalogCodes.checkDigitValid("1M8GDM9AXKP042788"));
        assertEquals(Boolean.FALSE, VehicleCatalogCodes.checkDigitValid("1M8GDM9A1KP042788"));
        assertNull(VehicleCatalogCodes.checkDigitValid("ABC"));
    }

    @Test
    void closedListsRejectUnknownValues() {
        assertEquals("DIESEL", VehicleCatalogCodes.oneOf(" diesel ", VehicleCatalogCodes.FUEL_TYPES, "fuelType"));
        assertNull(VehicleCatalogCodes.oneOf("", VehicleCatalogCodes.FUEL_TYPES, "fuelType"));
        assertThrows(IllegalArgumentException.class,
                () -> VehicleCatalogCodes.oneOf("NUCLEAR", VehicleCatalogCodes.FUEL_TYPES, "fuelType"));
    }
}
