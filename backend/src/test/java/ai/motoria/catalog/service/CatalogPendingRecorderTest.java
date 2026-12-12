package ai.motoria.catalog.service;

import ai.motoria.catalog.domain.CatalogEnums;
import ai.motoria.catalog.domain.CatalogPending;
import ai.motoria.catalog.domain.CatalogPendingListing;
import ai.motoria.catalog.repository.CatalogPendingListingRepository;
import ai.motoria.catalog.repository.CatalogPendingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** OWASP A04: one listing cannot flood the inbox of the ADMIN with free text of the seller (design D5). */
@ExtendWith(MockitoExtension.class)
class CatalogPendingRecorderTest {

    private static final UUID LISTING = UUID.randomUUID();

    @Mock
    CatalogPendingRepository pendingRepository;

    @Mock
    CatalogPendingListingRepository usageRepository;

    @InjectMocks
    CatalogPendingRecorder recorder;

    @BeforeEach
    void setUp() {
        recorder.maxSellerNamesPerListing = 5;
    }

    @Test
    void aNewNameOfTheSellerIsRecordedUnderTheLimit() {
        when(pendingRepository.findByCode(CatalogEnums.PendingLevel.MAKE, "CHERY")).thenReturn(Optional.empty());
        when(usageRepository.countOpenSellerNames(LISTING)).thenReturn(4L);

        recorder.recordInTransaction(CatalogEnums.PendingLevel.MAKE, "CHERY", null, "Chery", 2022,
                CatalogEnums.PendingOrigin.SELLER, null, LISTING);

        verify(pendingRepository).persist(any(CatalogPending.class));
        verify(usageRepository).persist(any(CatalogPendingListing.class));
    }

    @Test
    void aNewNameOfTheSellerAboveTheLimitIsNotRecorded() {
        when(pendingRepository.findByCode(CatalogEnums.PendingLevel.MAKE, "ZZZ")).thenReturn(Optional.empty());
        when(usageRepository.countOpenSellerNames(LISTING)).thenReturn(5L);

        recorder.recordInTransaction(CatalogEnums.PendingLevel.MAKE, "ZZZ", null, "zzz", 2022,
                CatalogEnums.PendingOrigin.SELLER, null, LISTING);

        verify(pendingRepository, never()).persist(any(CatalogPending.class));
        verify(usageRepository, never()).persist(any(CatalogPendingListing.class));
    }

    @Test
    void theRegistryIsNeverLimited() {
        when(pendingRepository.findByCode(CatalogEnums.PendingLevel.MAKE, "CHERY")).thenReturn(Optional.empty());

        recorder.recordInTransaction(CatalogEnums.PendingLevel.MAKE, "CHERY", null, "Chery", 2022,
                CatalogEnums.PendingOrigin.REGISTRY, null, LISTING);

        verify(usageRepository, never()).countOpenSellerNames(any());
        verify(pendingRepository).persist(any(CatalogPending.class));
    }
}
