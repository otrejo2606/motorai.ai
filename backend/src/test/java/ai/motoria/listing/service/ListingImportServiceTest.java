package ai.motoria.listing.service;

import ai.motoria.common.port.GeoPlace;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.geo.service.GeoPlaceService;
import ai.motoria.listing.domain.Province;
import ai.motoria.listing.domain.Transmission;
import ai.motoria.listing.dto.CreateListingRequest;
import ai.motoria.listing.dto.ListingImportViews.ImportReport;
import ai.motoria.listing.dto.ListingImportViews.ImportRow;
import ai.motoria.listing.dto.ListingResponse;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Dealer CSV: Spanish labels, recommended canton (warning, not error) and a concrete error per row. Synthetic data. */
@QuarkusTest
class ListingImportServiceTest {

    static final String HEADER = "placa,precio,moneda,km,provincia,cantón,transmision,titulo\n";
    static final GeoPlace ESCAZU = new GeoPlace("SAN_JOSE", "102", "Escazú", null, null, 9.92, -84.13);

    @Inject
    ListingImportService service;

    @InjectMock
    ListingService listingService;

    @InjectMock
    VehicleRegistryPort vehicleRegistryPort;

    @InjectMock
    GeoPlaceService geoPlaceService;

    @BeforeEach
    void setUp() {
        ListingResponse created = mock(ListingResponse.class);
        when(created.id()).thenReturn(UUID.randomUUID());
        when(listingService.createImported(any())).thenReturn(created);
        when(vehicleRegistryPort.registerPlate(anyString(), anyString())).thenReturn(UUID.randomUUID());
        when(geoPlaceService.cantonByName(anyString(), anyString())).thenReturn(Optional.empty());
        when(geoPlaceService.cantonByName("SAN_JOSE", "Escazú")).thenReturn(Optional.of(ESCAZU));
        when(geoPlaceService.find("102", null)).thenReturn(Optional.of(ESCAZU));
    }

    @Test
    void spanishLabelsAreAcceptedAndTheCantonNameBecomesItsCode() {
        ImportReport report = service.importCsv(HEADER + "TST101,9500000,CRC,45000,San José,Escazú,Automática,Yaris\n");

        assertEquals(1, report.created());
        ImportRow row = report.rows().get(0);
        assertEquals("CREATED", row.status());
        assertEquals(List.of(), row.warnings());
        ArgumentCaptor<CreateListingRequest> request = ArgumentCaptor.forClass(CreateListingRequest.class);
        verify(listingService).createImported(request.capture());
        assertEquals(Province.SAN_JOSE, request.getValue().province());
        assertEquals(Transmission.AUTOMATIC, request.getValue().transmission());
        assertEquals("102", request.getValue().cantonCode());
    }

    @Test
    void codesStillWorkAndACantonCodeIsAccepted() {
        ImportReport report = service.importCsv(HEADER + "TST102,9500000,CRC,45000,SAN_JOSE,102,AUTOMATIC,\n");

        assertEquals(1, report.created());
        ArgumentCaptor<CreateListingRequest> request = ArgumentCaptor.forClass(CreateListingRequest.class);
        verify(listingService).createImported(request.capture());
        assertEquals("102", request.getValue().cantonCode());
    }

    @Test
    void aMissingOrUnknownCantonIsAWarningNotAnError() {
        ImportReport report = service.importCsv(HEADER
                + "TST103,9500000,CRC,45000,San José,,Manual,\n"
                + "TST104,9500000,CRC,45000,Heredia,Escazú,Manual,\n"
                + "TST105,9500000,CRC,45000,San José,Cantón inventado,Manual,\n");

        assertEquals(3, report.created());
        assertEquals(0, report.failed());
        assertEquals(List.of("CANTON_MISSING"), report.rows().get(0).warnings());
        // Escazú is not a canton of Heredia: the draft is created without canton.
        assertEquals(List.of("CANTON_UNKNOWN"), report.rows().get(1).warnings());
        assertEquals(List.of("CANTON_UNKNOWN"), report.rows().get(2).warnings());
        ArgumentCaptor<CreateListingRequest> request = ArgumentCaptor.forClass(CreateListingRequest.class);
        verify(listingService, times(3)).createImported(request.capture());
        assertTrue(request.getAllValues().stream().allMatch(value -> value.cantonCode() == null));
    }

    @Test
    void withoutTheCantonColumnEveryRowIsCreatedWithAWarning() {
        ImportReport report = service.importCsv("placa,precio,km,provincia,transmision\nTST106,9500000,45000,Limón,CVT\n");

        assertEquals(1, report.created());
        assertEquals(List.of("CANTON_MISSING"), report.rows().get(0).warnings());
    }

    @Test
    void aFailedRowSaysItsNumberFieldReasonAndValue() {
        ImportReport report = service.importCsv(HEADER
                + "TST107,9500000,CRC,45000,,Escazú,Manual,\n"
                + "TST108,9500000,CRC,45000,Atlántida,,Manual,\n"
                + "TST109,barato,CRC,45000,San José,,Manual,\n"
                + "TST110,9500000,CRC,45000,San José,,Turbo,\n"
                + "TST111,9500000,CRC,9999999,San José,,Manual,\n");

        assertEquals(0, report.created());
        assertEquals(5, report.failed());
        verify(listingService, never()).createImported(any());
        assertRow(report.rows().get(0), 2, "provincia", "REQUIRED", null);
        assertRow(report.rows().get(1), 3, "provincia", "UNKNOWN_VALUE", "Atlántida");
        assertRow(report.rows().get(2), 4, "precio", "NOT_A_NUMBER", "barato");
        assertRow(report.rows().get(3), 5, "transmision", "UNKNOWN_VALUE", "Turbo");
        assertRow(report.rows().get(4), 6, "km", "OUT_OF_RANGE", "9999999");
    }

    private static void assertRow(ImportRow row, int number, String field, String reason, String value) {
        assertEquals("FAILED", row.status());
        assertEquals(number, row.row());
        assertEquals(field, row.field());
        assertEquals(reason, row.reason());
        if (value == null) {
            assertNull(row.value());
        } else {
            assertEquals(value, row.value());
        }
    }
}
