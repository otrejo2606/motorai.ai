package ai.motoria.highend.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.port.ListingSegmentPort;
import ai.motoria.highend.domain.CollectionStatus;
import ai.motoria.highend.domain.ListingSegment;
import ai.motoria.highend.domain.SegmentOverride;
import ai.motoria.highend.domain.SegmentSettings;
import ai.motoria.highend.dto.HighEndRequests;
import ai.motoria.highend.repository.CollectionProfileRepository;
import ai.motoria.highend.repository.ListingSegmentRepository;
import ai.motoria.highend.repository.SegmentSettingsRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-gama-alta-coleccion: the rules decide and copy the public flags to the listing; the seller marks a collection
 * vehicle of 25 years or more; the backoffice includes or excludes with a reason.
 */
class SegmentServiceTest {

    private final SegmentSettingsRepository settings = mock(SegmentSettingsRepository.class);
    private final ListingSegmentRepository segments = mock(ListingSegmentRepository.class);
    private final CollectionProfileRepository profiles = mock(CollectionProfileRepository.class);
    private final ListingSegmentPort listings = mock(ListingSegmentPort.class);
    private SegmentService service;
    private final UUID listingId = UUID.randomUUID();
    private final UUID sellerId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new SegmentService();
        service.settingsRepository = settings;
        service.segments = segments;
        service.profiles = profiles;
        service.listings = listings;
        service.usdCrcRate = new BigDecimal("505");
        SegmentSettings rules = SegmentSettings.defaults();
        rules.change(new SegmentSettings.Change(List.of("MERCEDES-BENZ"), List.of(), List.of("AMG"), true,
                new BigDecimal("35000000"), 25, new BigDecimal("500000"), new BigDecimal("1000"), 7, 180, null),
                "admin", java.time.Instant.now());
        when(settings.current()).thenReturn(rules);
        when(segments.findByIdOptional(listingId)).thenReturn(Optional.empty());
        when(segments.findForUpdate(listingId)).thenReturn(Optional.empty());
    }

    private void facts(String brand, String makeCode, int year, String price) {
        when(listings.facts(listingId)).thenReturn(Optional.of(new ListingSegmentPort.Facts(listingId, sellerId,
                "PUBLISHED", "CAR", brand + " " + year, brand, "Modelo", makeCode, null, null, new BigDecimal(price),
                "CRC", year, 80_000, "MOT-1", "SAN_JOSE")));
    }

    @Test
    void aPremiumMakeIsStoredAndCopiedToTheListing() {
        facts("Mercedes-Benz", "MERCEDES-BENZ", 2013, "12900000");
        ListingSegment segment = service.evaluate(listingId).orElseThrow();
        assertTrue(segment.isHighEnd());
        assertEquals(List.of("MAKE"), segment.getReasons());
        verify(segments).persist(any(ListingSegment.class));
        verify(listings).applySegment(listingId, true, false, false);
    }

    @Test
    void aListingOutsideTheRulesIsNotStored() {
        facts("Kia", "KIA", 2018, "9000000");
        service.evaluate(listingId);
        verify(listings).applySegment(listingId, false, false, false);
    }

    @Test
    void onlyAVehicleOfTwentyFiveYearsOrMoreIsMarkedAsCollection() {
        int recent = LocalDate.now(SegmentService.COSTA_RICA).getYear() - 24;
        facts("Toyota", "TOYOTA", recent, "20000000");
        HighEndRequests.CollectionMark mark = new HighEndRequests.CollectionMark(true, "2F", true, true, null, true,
                true, "Rojo", null, null, null, 3, null);
        BusinessRuleException tooRecent = assertThrows(BusinessRuleException.class,
                () -> service.markCollection(sellerId, listingId, mark));
        assertEquals("HIGH_END_COLLECTION_TOO_RECENT", tooRecent.getCode());

        facts("Toyota", "TOYOTA", recent - 1, "20000000");
        ListingSegment segment = service.markCollection(sellerId, listingId, mark);
        assertEquals(CollectionStatus.PENDING, segment.getCollectionStatus());
        assertThrows(ForbiddenOperationException.class,
                () -> service.markCollection(UUID.randomUUID(), listingId, mark), "only the seller");
    }

    @Test
    void theBackofficeIncludesWithAReason() {
        facts("Kia", "KIA", 2023, "20000000");
        assertThrows(InvalidRequestException.class, () -> service.override(listingId,
                new HighEndRequests.ManualDecision(SegmentOverride.INCLUDE, " "), "bo"));
        ListingSegment segment = service.override(listingId,
                new HighEndRequests.ManualDecision(SegmentOverride.INCLUDE, "Edición especial importada"), "bo");
        assertTrue(segment.isHighEnd());
        assertEquals(List.of("MANUAL"), segment.getReasons());
        verify(listings).applySegment(listingId, true, false, false);
    }
}
