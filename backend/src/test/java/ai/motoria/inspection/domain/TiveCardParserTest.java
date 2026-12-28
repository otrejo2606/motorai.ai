package ai.motoria.inspection.domain;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-lectura-tive-dekra: tolerant reading of the TIVE card text (fictitious fixtures in tive/). */
class TiveCardParserTest {

    static String fixture(String name) {
        try (InputStream input = TiveCardParserTest.class.getClassLoader().getResourceAsStream("tive/" + name)) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }

    @Test
    void favorableCardWithLabelsOnTheSameLine() {
        TiveData data = TiveCardParser.parse(fixture("01-favorable.txt"));

        assertEquals("001-05112026-0000101", data.cardNumber());
        assertEquals("TVE101", data.plate());
        assertEquals("9ZZTVE01FAV000101", data.vin());
        assertEquals("TOYOTA", data.brand());
        assertEquals("RAV4", data.style());
        assertEquals("LE", data.model());
        assertEquals(2019, data.modelYear());
        assertEquals(48210, data.previousOdometerKm());
        assertEquals(60125, data.odometerKm());
        assertEquals(LocalDate.of(2026, 11, 5), data.inspectionDate());
        assertNull(data.reinspectionDeadline());
        assertEquals(YearMonth.of(2027, 11), data.validUntil());
        assertTrue(data.defects().isEmpty());
        assertEquals(4, data.measurements().size());
        assertEquals("OPACITY", data.measurements().get(0).kind());
        assertEquals("OPACIDAD=0,21k[m-1]", data.measurements().get(0).value());
        assertEquals("BRAKES", data.measurements().get(3).kind());
        assertEquals("Favorable", data.resultText());
        assertEquals("ITV Periódica", data.serviceType());
        assertEquals("DEKRA99-DEMO", data.station());
    }

    @Test
    void valuesOnTheNextLineAndDefectsSplitOverLines() {
        TiveData data = TiveCardParser.parse(fixture("02-favorable-leves.txt"));

        assertEquals("TVE202", data.plate());
        assertEquals("9ZZTVE02LEV000202", data.vin());
        assertEquals("NISSAN", data.brand());
        assertEquals("X-TRAIL", data.style());
        assertEquals("SENSE", data.model());
        assertEquals(2017, data.modelYear());
        assertEquals(88340, data.previousOdometerKm());
        assertEquals(101275, data.odometerKm());
        assertEquals(LocalDate.of(2026, 9, 12), data.inspectionDate());
        assertNull(data.reinspectionDeadline());
        assertEquals(YearMonth.of(2027, 9), data.validUntil());
        assertEquals(2, data.defects().size());
        TiveData.Defect tyres = data.defects().get(0);
        assertEquals("8.3", tyres.code());
        assertEquals("Llantas", tyres.group());
        assertEquals("(8.3.4) Desgaste anormal en la banda de rodadura - 2º Eje", tyres.description());
        assertEquals(TiveRating.LEVE, tyres.rating());
        TiveData.Defect lights = data.defects().get(1);
        assertEquals("1.2", lights.code());
        assertEquals("Luces", lights.group());
        assertEquals("(1.2.1) Faro de niebla delantero derecho sin funcionar", lights.description());
        assertEquals(TiveRating.LEVE, lights.rating());
        assertEquals("Favorable con defectos leve", data.resultText());
        assertEquals("ITV Periódica", data.serviceType());
    }

    @Test
    void unfavorableCardWithReinspectionDeadline() {
        TiveData data = TiveCardParser.parse(fixture("03-desfavorable-grave.txt"));

        assertEquals(LocalDate.of(2027, 1, 15), data.reinspectionDeadline());
        assertNull(data.validUntil());
        assertEquals(List.of(TiveRating.GRAVE, TiveRating.LEVE), data.defects().stream().map(TiveData.Defect::rating).toList());
        assertEquals("Frenos", data.defects().get(0).group());
        assertEquals("Desfavorable", data.resultText());
        assertEquals(TiveRating.GRAVE, data.worstRating());
    }

    @Test
    void veryGraveDefectAndReinspectionService() {
        TiveData data = TiveCardParser.parse(fixture("04-muy-grave.txt"));

        assertEquals("6.2", data.defects().get(0).code());
        assertEquals("Dirección", data.defects().get(0).group());
        assertEquals(TiveRating.MUY_GRAVE, data.defects().get(0).rating());
        assertEquals(TiveRating.GRAVE, data.defects().get(1).rating());
        assertEquals("MONTERO SPORT", data.style());
        assertEquals("Reinspección", data.serviceType());
        assertEquals(TiveRating.MUY_GRAVE, data.worstRating());
    }

    @Test
    void ocrNoiseUpperCaseAndMisreadVinLetters() {
        TiveData data = TiveCardParser.parse(fixture("05-incoherente.txt"));

        assertEquals("CL505505", data.plate());
        assertEquals("9ZZTVE051NC000505", data.vin());
        assertEquals("ISUZU", data.brand());
        assertEquals(150200, data.previousOdometerKm());
        assertEquals(141900, data.odometerKm());
        assertEquals(YearMonth.of(2026, 3), data.validUntil());
        assertEquals(TiveRating.GRAVE, data.defects().get(0).rating());
        assertEquals("Favorable con defectos leve", data.resultText());
    }

    @Test
    void normalizers() {
        assertEquals("ABC123", TiveCardParser.plate("abc-123"));
        assertEquals("MOT123456", TiveCardParser.plate("MOT 123456"));
        assertEquals(62795, TiveCardParser.km("62795 Km"));
        assertEquals(62795, TiveCardParser.km("62.795 km"));
        assertEquals(1609, TiveCardParser.km("1000 millas"));
        assertEquals(LocalDate.of(2026, 7, 10), TiveCardParser.date("10/07/2026 6:07:29 P. M."));
        assertEquals(LocalDate.of(2026, 7, 10), TiveCardParser.date("2026-07-10"));
        assertNull(TiveCardParser.date("31/02/2026"));
        assertEquals(YearMonth.of(2028, 6), TiveCardParser.validUntil("junio 2028"));
        assertEquals(YearMonth.of(2028, 6), TiveCardParser.validUntil("JUN-2028"));
        assertEquals(YearMonth.of(2028, 6), TiveCardParser.validUntil("06/2028"));
        assertEquals(YearMonth.of(2028, 9), TiveCardParser.validUntil("September 2028"));
        assertNull(TiveCardParser.vin("ABC"));
        assertEquals("1HGCM82633A004352", TiveCardParser.vin("1HGCM82633AOO4352"));
        assertNull(TiveCardParser.text("----", 10));
    }

    @Test
    void ratingsInAnyCase() {
        assertEquals(TiveRating.MUY_GRAVE, TiveRating.parse("muy grave").orElseThrow());
        assertEquals(TiveRating.MUY_GRAVE, TiveRating.parse("Peligroso").orElseThrow());
        assertEquals(TiveRating.GRAVE, TiveRating.parse("GRAVE").orElseThrow());
        assertEquals(TiveRating.LEVE, TiveRating.parse("Leve").orElseThrow());
        assertTrue(TiveRating.parse("otro").isEmpty());
    }

    @Test
    void fieldsReadByTheAiGoThroughTheSameRules() {
        TiveData data = TiveCardParser.fromFields(Map.of("plate", "tve 900", "vin", "9ZZDEM0STUB000042",
                        "odometerKm", "71.450 Km", "inspectionDate", "15/03/2026", "validUntil", "marzo 2027",
                        "modelYear", "2019", "cardNumber", "No 900-15032026-0000042"),
                List.of(new TiveData.Defect("1.2", "Luces", "(1.2.1) Faro", TiveRating.LEVE)), List.of());

        assertEquals("TVE900", data.plate());
        assertEquals(71450, data.odometerKm());
        assertEquals(YearMonth.of(2027, 3), data.validUntil());
        assertEquals("900-15032026-0000042", data.cardNumber());
        assertEquals(1, data.defects().size());
    }

    @Test
    void emptyText() {
        TiveData data = TiveCardParser.parse("  ");
        assertNull(data.plate());
        assertTrue(data.defects().isEmpty());
    }
}
