package ai.motoria.inspection.service;

import ai.motoria.inspection.domain.TiveCardParser;
import ai.motoria.inspection.domain.TiveData;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-informe-vehiculo: both odometers of a stored TIVE card reach the vehicle history, always in kilometers. */
class VehicleInspectionHistoryPortAdapterTest {

    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();

    private VehicleInspectionHistoryPortAdapter adapter() {
        VehicleInspectionHistoryPortAdapter adapter = new VehicleInspectionHistoryPortAdapter();
        adapter.objectMapper = mapper;
        return adapter;
    }

    @Test
    void theStoredCardGivesBothOdometersAndACardInMilesArrivesInKilometers() throws Exception {
        // A card printed in miles (an imported vehicle): the reader of the card converts, the history never does.
        TiveData data = new TiveData(null, null, null, "Toyota", "RAV4", "LE", 2018,
                TiveCardParser.km("50.000 millas"), TiveCardParser.km("62.000 MI"), LocalDate.of(2026, 6, 22), null,
                null, null, null, "Favorable", "ITV Periódica", null);

        Optional<TiveData> read = adapter().read(mapper.writeValueAsString(data));

        assertEquals(99779, read.orElseThrow().odometerKm());
        assertEquals(80467, read.orElseThrow().previousOdometerKm());
        assertEquals(LocalDate.of(2026, 6, 22), read.orElseThrow().inspectionDate());
    }

    @Test
    void anUnreadableOrEmptyCardGivesNothing() {
        assertTrue(adapter().read(null).isEmpty());
        assertTrue(adapter().read(" ").isEmpty());
        assertTrue(adapter().read("{not json").isEmpty());
    }
}
