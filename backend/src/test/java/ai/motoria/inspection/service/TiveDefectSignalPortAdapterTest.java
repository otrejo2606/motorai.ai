package ai.motoria.inspection.service;

import ai.motoria.common.port.TiveDefectSignalPort;
import ai.motoria.inspection.domain.TiveCard;
import ai.motoria.inspection.domain.TiveData;
import ai.motoria.inspection.domain.TiveRating;
import ai.motoria.inspection.repository.TiveCardRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** add-marketplace-accesorios: the defects of a confirmed card reach the marketplace with their group. */
class TiveDefectSignalPortAdapterTest {

    private static TiveData data(List<TiveData.Defect> defects) {
        return new TiveData("001", "DEMO001", "9ZZ", "MITSUBISHI", "OUTLANDER", "GLS", 2016, null, null,
                LocalDate.of(2026, 11, 5), null, null, defects, List.of(), null, null, null);
    }

    @Test
    void signalOfTheConfirmedCardOfThePlate() {
        TiveDefectSignalPortAdapter adapter = new TiveDefectSignalPortAdapter();
        adapter.cards = mock(TiveCardRepository.class);
        adapter.tiveCardService = mock(TiveCardService.class);
        TiveCard card = mock(TiveCard.class);
        UUID listing = UUID.randomUUID();
        when(card.getListingId()).thenReturn(listing);
        when(adapter.cards.findConfirmedByPlate("DEMO001")).thenReturn(Optional.of(card));
        when(adapter.tiveCardService.data(card)).thenReturn(data(List.of(
                new TiveData.Defect("8.3", "Llantas", "(8.3.4) Desgaste anormal en la banda de rodadura - 2º Eje",
                        TiveRating.LEVE),
                new TiveData.Defect("1.2", "Luces", "Faro", TiveRating.LEVE))));
        TiveDefectSignalPort.DefectSignal signal = adapter.forPlate("demo001").orElseThrow();
        assertEquals(listing, signal.listingId());
        assertEquals(2, signal.defects().size());
        assertEquals("Llantas", signal.defects().get(0).group());
        assertEquals("LEVE", signal.defects().get(0).rating());
        assertEquals(LocalDate.of(2026, 11, 5), signal.inspectionDate());
    }

    @Test
    void noSignalWithoutDefects() {
        TiveDefectSignalPortAdapter adapter = new TiveDefectSignalPortAdapter();
        adapter.cards = mock(TiveCardRepository.class);
        adapter.tiveCardService = mock(TiveCardService.class);
        TiveCard card = mock(TiveCard.class);
        UUID listing = UUID.randomUUID();
        when(adapter.cards.findConfirmed(listing)).thenReturn(Optional.of(card));
        when(adapter.tiveCardService.data(card)).thenReturn(data(List.of()));
        assertTrue(adapter.forListing(listing).isEmpty());
    }
}
