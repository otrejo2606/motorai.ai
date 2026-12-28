package ai.motoria.inspection.service;

import ai.motoria.common.port.TrustSealEvidencePort.SuspensionSignals;
import ai.motoria.inspection.domain.TiveCardParser;
import ai.motoria.inspection.domain.TivePolicy;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-lectura-tive-dekra: a MUY GRAVE defect of the confirmed card is a mechanical risk of the seal. */
class TiveSealSignalsTest {

    private static String fixture(String name) {
        try (InputStream input = TiveSealSignalsTest.class.getClassLoader().getResourceAsStream("tive/" + name)) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }

    @Test
    void onlyTheRatingsThatSuspendBecomeCodes() {
        assertEquals(List.of("TIVE_6.2"), TiveSealSignals.criticalCodes(TiveCardParser.parse(fixture("04-muy-grave.txt")),
                TivePolicy.Settings.defaults()));
        assertTrue(TiveSealSignals.criticalCodes(TiveCardParser.parse(fixture("03-desfavorable-grave.txt")),
                TivePolicy.Settings.defaults()).isEmpty());
    }

    @Test
    void tiveCodesJoinTheMechanicalRisksEvenWithoutInspections() {
        SuspensionSignals signals = InspectionTrustSealPortAdapter.withTive(SuspensionSignals.NONE, List.of("TIVE_6.2"));

        assertEquals(List.of("TIVE_6.2"), signals.mechanicalCritical());
        assertSame(SuspensionSignals.NONE, InspectionTrustSealPortAdapter.withTive(SuspensionSignals.NONE, List.of()));
    }
}
