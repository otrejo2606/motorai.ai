package ai.motoria.inspection.domain;

import ai.motoria.common.port.ObdProtocol;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-lectura-obd: one generic reading for the report of any scanner, checked against generic fixtures. */
class ObdReportParserTest {

    static String fixture(String name) {
        try (InputStream input = ObdReportParserTest.class.getResourceAsStream("/obd/" + name)) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static List<String> codes(ObdReportParser.ParsedReport report) {
        return report.codes().stream().map(ObdReportParser.ParsedCode::code).toList();
    }

    private static ObdReportParser.ParsedCode code(ObdReportParser.ParsedReport report, String code) {
        return report.codes().stream().filter(item -> item.code().equals(code)).findFirst().orElseThrow();
    }

    @Test
    void csvWithColumnsReadsCodeStatusAndDescription() {
        ObdReportParser.ParsedReport report = ObdReportParser.parse(fixture("01-columnas.csv"));

        assertEquals(List.of("P0301", "P0420", "C0035"), codes(report));
        assertEquals(ObdCodeStatus.ACTIVE, code(report, "P0301").status());
        assertEquals(ObdCodeStatus.PENDING, code(report, "P0420").status());
        assertEquals(ObdCodeStatus.ACTIVE, code(report, "C0035").status());
        assertEquals("Falla de encendido cilindro 1", code(report, "P0301").reportDescription());
    }

    @Test
    void csvWithColumnsInAnotherOrderAndLowerCase() {
        ObdReportParser.ParsedReport report = ObdReportParser.parse(fixture("02-otro-orden.csv"));

        assertEquals(List.of("P0118", "P0442", "U0121"), codes(report));
        assertEquals(ObdCodeStatus.ACTIVE, code(report, "P0118").status());
        assertEquals(ObdCodeStatus.PENDING, code(report, "P0442").status());
        assertEquals(ObdCodeStatus.PERMANENT, code(report, "U0121").status());
        assertEquals("Engine coolant temperature circuit high", code(report, "P0118").reportDescription());
    }

    @Test
    void handheldScannerTextUsesSectionHeadersVinAndOdometer() {
        ObdReportParser.ParsedReport report = ObdReportParser.parse(fixture("03-escaner-mano.txt"));

        assertEquals(List.of("P0171", "P0300", "P0128"), codes(report));
        assertEquals(ObdCodeStatus.ACTIVE, code(report, "P0300").status());
        assertEquals(ObdCodeStatus.PENDING, code(report, "P0128").status());
        assertEquals("9ZZMTRA12PC000184", report.vin());
        assertEquals(84250, report.odometerKm());
    }

    @Test
    void messyPastedTextKeepsTheBaseCodeTheFailureByteAndDedupes() {
        ObdReportParser.ParsedReport report = ObdReportParser.parse(fixture("04-pegado-desordenado.txt"));

        assertEquals(List.of("P0301", "U0100", "B1A00", "P0420"), codes(report));
        assertEquals("00", code(report, "P0301").faultByte());
        assertEquals(ObdCodeStatus.ACTIVE, code(report, "P0301").status());
        assertEquals("87", code(report, "U0100").faultByte());
        assertEquals(ObdCodeStatus.UNKNOWN, code(report, "U0100").status());
        assertEquals("4B", code(report, "B1A00").faultByte());
        assertEquals(ObdCodeStatus.PENDING, code(report, "P0420").status());
    }

    @Test
    void englishReportConvertsMilesAndKeepsTheMostSeriousStatus() {
        ObdReportParser.ParsedReport report = ObdReportParser.parse(fixture("05-english-report.txt"));

        assertEquals(List.of("P0335", "P0700", "P0456"), codes(report));
        // Confirmed and permanent: the confirmed state wins.
        assertEquals(ObdCodeStatus.ACTIVE, code(report, "P0335").status());
        assertEquals(ObdCodeStatus.PENDING, code(report, "P0456").status());
        assertEquals("9ZZMTRB34RC000527", report.vin());
        assertTrue(report.odometerKm() >= 84_100 && report.odometerKm() <= 84_200);
    }

    @Test
    void multiModuleScanReadsEveryModule() {
        ObdReportParser.ParsedReport report = ObdReportParser.parse(fixture("06-multimodulo.txt"));

        assertEquals(List.of("P0217", "P0102", "P0741", "C0110", "B0001"), codes(report));
        assertEquals(ObdCodeStatus.ACTIVE, code(report, "P0217").status());
        assertEquals(ObdCodeStatus.HISTORY, code(report, "P0102").status());
        assertEquals(ObdCodeStatus.ACTIVE, code(report, "B0001").status());
    }

    @Test
    void partNumbersHexDatesAndVoltagesAreNotCodes() {
        ObdReportParser.ParsedReport report = ObdReportParser.parse(fixture("07-falsos-positivos.txt"));

        assertTrue(report.codes().isEmpty());
        assertTrue(report.noCodes());
        assertEquals("9ZZMTRC56SC000001", report.vin());
    }

    @Test
    void obd1NumbersOnlyForAnObd1VehicleWithALabelOrInTheCatalog() {
        String text = fixture("08-obd1-destello.txt");

        ObdReportParser.ParsedReport obd1 = ObdReportParser.parse(text, ObdProtocol.OBD_I, Set.of("12", "21", "55"));
        assertEquals(List.of("12", "21"), codes(obd1));
        assertEquals("sensor de oxigeno", code(obd1, "21").reportDescription());

        // The same text for an OBD-II vehicle: numbers are never codes.
        assertTrue(ObdReportParser.parse(text, ObdProtocol.OBD_II, Set.of("12", "21")).codes().isEmpty());
    }

    @Test
    void obd1BareNumbersNeedTheCatalogAndUnitsAreIgnored() {
        String text = "12 v bateria\n55 kpa\n31\n2024\n";

        assertTrue(ObdReportParser.parse(text, ObdProtocol.OBD_I, Set.of()).codes().isEmpty());
        assertEquals(List.of("31"), codes(ObdReportParser.parse(text, ObdProtocol.OBD_I, Set.of("31", "55", "12"))));
    }

    @Test
    void separatorsAndLowerCaseAreTolerated() {
        ObdReportParser.ParsedReport report = ObdReportParser.parse("p0 301\nP-0171\nc0035:4b\n");

        assertEquals(List.of("P0301", "P0171", "C0035"), codes(report));
        assertEquals("4B", code(report, "C0035").faultByte());
    }

    @Test
    void codesInsideOtherTokensAreIgnored() {
        ObdReportParser.ParsedReport report = ObdReportParser.parse(
                "pieza 12345-P0420X\nserie P03011\n#C0035A\nhttp://x.test/P0301\nP4123 U4000\nv1.P0300.2\n");

        assertTrue(report.codes().isEmpty());
    }

    @Test
    void statusOnTheFollowingLineAppliesToTheLastCode() {
        ObdReportParser.ParsedReport report = ObdReportParser.parse("P0101 Flujo de aire\nEstado: pendiente\nP0500\n");

        assertEquals(ObdCodeStatus.PENDING, code(report, "P0101").status());
        assertEquals(ObdCodeStatus.UNKNOWN, code(report, "P0500").status());
    }

    @Test
    void emptyTextHasNoCodes() {
        assertTrue(ObdReportParser.parse("").codes().isEmpty());
        assertTrue(ObdReportParser.parse(null).codes().isEmpty());
    }

    @Test
    void readsAtMostSixtyCodes() {
        StringBuilder text = new StringBuilder();
        for (int index = 0; index < 80; index++) {
            text.append(String.format("P1%03X%n", index));
        }
        assertEquals(ObdReportParser.MAX_CODES, ObdReportParser.parse(text.toString()).codes().size());
    }
}
