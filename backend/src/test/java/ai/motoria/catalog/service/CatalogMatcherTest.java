package ai.motoria.catalog.service;

import ai.motoria.catalog.domain.CatalogEnums;
import ai.motoria.catalog.domain.CatalogMake;
import ai.motoria.catalog.domain.CatalogModel;
import ai.motoria.catalog.domain.CatalogPending;
import ai.motoria.catalog.domain.CatalogVersion;
import ai.motoria.catalog.repository.CatalogMakeRepository;
import ai.motoria.catalog.repository.CatalogModelRepository;
import ai.motoria.catalog.repository.CatalogPendingRepository;
import ai.motoria.catalog.repository.CatalogVersionRepository;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.port.CatalogMatch;
import ai.motoria.common.port.CatalogMatchRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-catalogo-vehiculos (design D4 and D5): matching of the registry or seller text level by level, aliases decided
 * by an ADMIN, pending names with the listing as usage, and the check of a choice of the seller. Written, not run.
 */
@ExtendWith(MockitoExtension.class)
class CatalogMatcherTest {

    private static final UUID LISTING = UUID.fromString("00000000-0000-0000-0000-000000000041");

    @Mock
    CatalogMakeRepository makeRepository;

    @Mock
    CatalogModelRepository modelRepository;

    @Mock
    CatalogVersionRepository versionRepository;

    @Mock
    CatalogPendingRepository pendingRepository;

    @Mock
    CatalogPendingRecorder pendingRecorder;

    @Mock
    CatalogWmiService wmiService;

    @Mock
    CatalogQueryService queryService;

    @InjectMocks
    CatalogMatcher matcher;

    private static CatalogMake toyota() {
        return CatalogMake.create("TOYOTA", "Toyota", "AUTOMOVIL,CAMION");
    }

    private static CatalogModel corolla() {
        return CatalogModel.create("TOYOTA.COROLLA", "TOYOTA", "Corolla", CatalogEnums.VehicleType.AUTOMOVIL);
    }

    private static CatalogVersion xei() {
        return CatalogVersion.create("TOYOTA.COROLLA.2018.XEI", "TOYOTA.COROLLA", "XEi", 2018, 2022, "SEDAN",
                "GASOLINA", 1800, "FWD", "CVT", 4);
    }

    private static CatalogMatchRequest registry(String make, String model, String version, Integer year) {
        return new CatalogMatchRequest(LISTING, make, model, version, year, null, CatalogMatchRequest.REGISTRY);
    }

    @Test
    void registryTextMatchesMakeModelAndVersionOfTheYear() {
        when(makeRepository.findByIdOptional("TOYOTA")).thenReturn(Optional.of(toyota()));
        when(modelRepository.findByIdOptional("TOYOTA.COROLLA")).thenReturn(Optional.of(corolla()));
        when(versionRepository.listByModel("TOYOTA.COROLLA", true)).thenReturn(List.of(xei()));

        CatalogMatch match = matcher.match(registry("TOYOTA", "COROLLA", "XEI", 2020));

        assertEquals(new CatalogMatch("TOYOTA", "TOYOTA.COROLLA", "TOYOTA.COROLLA.2018.XEI"), match);
        verify(pendingRecorder, never()).record(any(), anyString(), any(), anyString(), any(), any(), any(), any());
    }

    @Test
    void unknownMakeIsRecordedAsPendingAndNothingBelowIsMatched() {
        when(wmiService.singleMake(null)).thenReturn(Optional.empty());

        CatalogMatch match = matcher.match(registry("Chery", "Tiggo 4", null, 2021));

        assertEquals(CatalogMatch.NONE, match);
        verify(pendingRecorder).record(CatalogEnums.PendingLevel.MAKE, "CHERY", null, "Chery", 2021,
                CatalogEnums.PendingOrigin.REGISTRY, null, LISTING);
    }

    @Test
    void unknownModelKeepsTheMakeAndIsRecordedUnderIt() {
        when(makeRepository.findByIdOptional("TOYOTA")).thenReturn(Optional.of(toyota()));

        CatalogMatch match = matcher.match(registry("Toyota", "Hilux", null, 2019));

        assertEquals(new CatalogMatch("TOYOTA", null, null), match);
        verify(pendingRecorder).record(CatalogEnums.PendingLevel.MODEL, "TOYOTA.HILUX", "TOYOTA", "Hilux", 2019,
                CatalogEnums.PendingOrigin.REGISTRY, null, LISTING);
    }

    @Test
    void aMakeMappedByTheAdminIsUsedAsAlias() {
        CatalogPending alias = CatalogPending.open(CatalogEnums.PendingLevel.MAKE, "MERCEDES", null, "MERCEDES",
                2018, CatalogEnums.PendingOrigin.REGISTRY, null);
        alias.decide(CatalogEnums.PendingStatus.MAPPED, "MERCEDES-BENZ", "admin-1", Instant.now(), null);
        when(makeRepository.findByIdOptional("MERCEDES")).thenReturn(Optional.empty());
        when(pendingRepository.findByCode(CatalogEnums.PendingLevel.MAKE, "MERCEDES")).thenReturn(Optional.of(alias));
        when(makeRepository.findByIdOptional("MERCEDES-BENZ"))
                .thenReturn(Optional.of(CatalogMake.create("MERCEDES-BENZ", "Mercedes-Benz", "AUTOMOVIL")));

        CatalogMatch match = matcher.match(registry("MERCEDES", null, null, 2018));

        assertEquals(new CatalogMatch("MERCEDES-BENZ", null, null), match);
        verify(pendingRecorder, never()).record(any(), anyString(), any(), anyString(), any(), any(), any(), any());
    }

    @Test
    void aVersionOutOfItsYearsIsPendingWithTheYearInItsCode() {
        when(makeRepository.findByIdOptional("TOYOTA")).thenReturn(Optional.of(toyota()));
        when(modelRepository.findByIdOptional("TOYOTA.COROLLA")).thenReturn(Optional.of(corolla()));
        when(versionRepository.listByModel("TOYOTA.COROLLA", true)).thenReturn(List.of(xei()));

        CatalogMatch match = matcher.match(new CatalogMatchRequest(LISTING, "Toyota", "Corolla", "XEi", 2012, null,
                CatalogMatchRequest.SELLER));

        assertEquals(new CatalogMatch("TOYOTA", "TOYOTA.COROLLA", null), match);
        verify(pendingRecorder).record(CatalogEnums.PendingLevel.VERSION, "TOYOTA.COROLLA.2012.XEI",
                "TOYOTA.COROLLA", "XEi", 2012, CatalogEnums.PendingOrigin.SELLER, null, LISTING);
    }

    @Test
    void blankMakeTextMatchesNothingAndRecordsNothing() {
        assertEquals(CatalogMatch.NONE, matcher.match(registry("  ", "Corolla", null, 2020)));
        verify(pendingRecorder, never()).record(any(), anyString(), any(), anyString(), any(), any(), any(), any());
    }

    @Test
    void proposedVersionCodeWithoutYearUsesTheModelAndTheSlug() {
        assertEquals("TOYOTA.COROLLA.XEI", CatalogMatcher.proposedVersionCode("TOYOTA.COROLLA", "XEI", null));
        assertEquals("TOYOTA.COROLLA.2020.XEI", CatalogMatcher.proposedVersionCode("TOYOTA.COROLLA", "XEI", 2020));
    }

    @Test
    void choiceOfTheSellerIsChecked() {
        when(makeRepository.findByIdOptional("TOYOTA")).thenReturn(Optional.of(toyota()));
        when(modelRepository.findByIdOptional("TOYOTA.COROLLA")).thenReturn(Optional.of(corolla()));
        when(versionRepository.findByIdOptional("TOYOTA.COROLLA.2018.XEI")).thenReturn(Optional.of(xei()));

        assertEquals(new CatalogMatch("TOYOTA", "TOYOTA.COROLLA", "TOYOTA.COROLLA.2018.XEI"),
                matcher.checkSelection("TOYOTA", "TOYOTA.COROLLA", "TOYOTA.COROLLA.2018.XEI", 2020));
        InvalidRequestException wrongYear = assertThrows(InvalidRequestException.class,
                () -> matcher.checkSelection("TOYOTA", "TOYOTA.COROLLA", "TOYOTA.COROLLA.2018.XEI", 2015));
        assertEquals("CATALOG_SELECTION_INVALID", wrongYear.getCode());
    }

    @Test
    void aModelWithoutItsMakeIsRejectedAndAnEmptyChoiceClearsTheCodes() {
        assertThrows(InvalidRequestException.class, () -> matcher.checkSelection(null, "TOYOTA.COROLLA", null, 2020));
        assertEquals(CatalogMatch.NONE, matcher.checkSelection(" ", null, null, 2020));
    }
}
