package ai.motoria.vehiclereport.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * add-informe-vehiculo: reading of the real NHTSA answers kept in src/test/resources/nhtsa (see its README).
 */
class NhtsaParserTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    static JsonNode fixture(String name) throws IOException {
        try (InputStream stream = NhtsaParserTest.class.getResourceAsStream("/nhtsa/" + name)) {
            assertNotNull(stream, name);
            return MAPPER.readTree(stream);
        }
    }

    @Test
    void aCleanDecodingKeepsWhatDescribesTheVehicle() throws IOException {
        VinData.Decoded decoded = NhtsaParser.decoded(fixture("vpic-decode-1HGCM82633A004352.json"));
        assertEquals("HONDA", decoded.make());
        assertEquals("Accord", decoded.model());
        assertEquals(2003, decoded.modelYear());
        assertEquals("AMERICAN HONDA MOTOR CO., INC.", decoded.manufacturer());
        assertEquals("PASSENGER CAR", decoded.vehicleType());
        assertEquals("Coupe", decoded.bodyClass());
        assertEquals("EX-V6", decoded.trim());
        assertEquals("UNITED STATES (USA)", decoded.plantCountry());
        assertEquals("MARYSVILLE", decoded.plantCity());
        assertEquals("Gasoline", decoded.fuelType());
        assertEquals("3.0", decoded.displacementLiters());
        assertEquals("6", decoded.engineCylinders());
        assertEquals("Automatic", decoded.transmission());
        assertEquals("2", decoded.doors());
        // ErrorCode "0": decoded clean, no note; empty values and "Not Applicable" are absent.
        assertNull(decoded.notes());
        assertNull(decoded.series());
        assertNull(decoded.driveType());
        assertTrue(decoded.identifiesModel());
    }

    @Test
    void aVinOfAnotherMarketDecodesOnlyPartlyAndCarriesTheNoteOfVpic() throws IOException {
        VinData.Decoded decoded = NhtsaParser.decoded(fixture("vpic-decode-check-digit-error.json"));
        assertEquals("TOYOTA", decoded.make());
        assertNull(decoded.model());
        assertEquals(2002, decoded.modelYear());
        assertTrue(decoded.notes().contains("Check Digit"));
        assertFalse(decoded.identifiesModel());
    }

    @Test
    void anAnswerWithoutAMakeHasNothingToShow() throws IOException {
        assertNull(NhtsaParser.decoded(MAPPER.readTree("{\"Count\":1,\"Results\":[{\"Make\":\"\",\"ErrorCode\":\"7\"}]}")));
        assertNull(NhtsaParser.decoded(MAPPER.readTree("{\"Count\":0,\"Results\":[]}")));
        assertNull(NhtsaParser.decoded(MAPPER.readTree("[]")));
        assertNull(NhtsaParser.decoded(null));
    }

    @Test
    void recallsKeepTheCampaignItsDateAndItsTexts() throws IOException {
        List<VinData.Recall> recalls = NhtsaParser.recalls(fixture("recalls-honda-accord-2003.json"));
        assertEquals(3, recalls.size());
        VinData.Recall takata = recalls.stream()
                .filter(recall -> "19V182000".equals(recall.campaignNumber())).findFirst().orElseThrow();
        // Day/month/year: the fixture also carries "27/06/2019".
        assertEquals(LocalDate.of(2019, 3, 6), takata.reportDate());
        assertEquals("19E068000", recalls.get(0).campaignNumber());
        assertEquals("AIR BAGS:FRONTAL:DRIVER SIDE:INFLATOR MODULE", takata.component());
        assertTrue(takata.summary().startsWith("Honda (American Honda Motor Co.) is recalling"));
        assertTrue(takata.consequence().contains("inflator"));
        assertTrue(takata.remedy().contains("free of charge"));
        assertFalse(takata.parkIt());
        // Newest first.
        for (int index = 1; index < recalls.size(); index++) {
            assertFalse(recalls.get(index).reportDate().isAfter(recalls.get(index - 1).reportDate()));
        }
    }

    @Test
    void anUnknownModelIsAnEmptyListAndAnUnexpectedAnswerIsNotAList() throws IOException {
        assertEquals(List.of(), NhtsaParser.recalls(fixture("recalls-unknown-model-http400.json")));
        assertNull(NhtsaParser.recalls(MAPPER.readTree("{\"message\":\"Forbidden\"}")));
        assertNull(NhtsaParser.recalls(MAPPER.readTree("\"oops\"")));
        assertNull(NhtsaParser.recalls(null));
    }

    @Test
    void longTextsAreCutAndItemsWithoutCampaignAreSkipped() throws IOException {
        String longText = "x".repeat(5000);
        JsonNode root = MAPPER.readTree("{\"Count\":2,\"results\":[{\"Summary\":\"no campaign\"},"
                + "{\"NHTSACampaignNumber\":\"20V000000\",\"ReportReceivedDate\":\"not a date\",\"Summary\":\""
                + longText + "\",\"parkIt\":true}]}");
        List<VinData.Recall> recalls = NhtsaParser.recalls(root);
        assertEquals(1, recalls.size());
        assertEquals(NhtsaParser.MAX_LONG, recalls.get(0).summary().length());
        assertNull(recalls.get(0).reportDate());
        assertTrue(recalls.get(0).parkIt());
    }
}
