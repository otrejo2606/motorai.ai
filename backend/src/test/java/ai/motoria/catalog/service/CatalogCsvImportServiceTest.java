package ai.motoria.catalog.service;

import ai.motoria.catalog.domain.CatalogEnums;
import ai.motoria.catalog.domain.CatalogModel;
import ai.motoria.catalog.domain.CatalogVersion;
import ai.motoria.catalog.dto.CatalogRequests;
import ai.motoria.catalog.dto.CatalogViews;
import ai.motoria.catalog.repository.CatalogModelRepository;
import ai.motoria.catalog.repository.CatalogVersionRepository;
import ai.motoria.common.exception.InvalidRequestException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-catalogo-vehiculos (design D7): CSV import of versions with a report per line; good lines load, bad lines are
 * reported, existing versions are skipped and a dry run writes nothing. The CSV texts are text blocks (no escapes).
 * Written, not run.
 */
@ExtendWith(MockitoExtension.class)
class CatalogCsvImportServiceTest {

    @Mock
    CatalogModelRepository modelRepository;

    @Mock
    CatalogVersionRepository versionRepository;

    @Mock
    CatalogAdminService adminService;

    @Mock
    CatalogAuditTrail auditTrail;

    @InjectMocks
    CatalogCsvImportService service;

    private static CatalogModel corolla() {
        return CatalogModel.create("TOYOTA.COROLLA", "TOYOTA", "Corolla", CatalogEnums.VehicleType.AUTOMOVIL);
    }

    @Test
    void goodLinesLoadAndBadLinesAreReportedWithTheirNumber() {
        when(modelRepository.findByIdOptional("TOYOTA.COROLLA")).thenReturn(Optional.of(corolla()));
        when(modelRepository.findByIdOptional("TOYOTA.HILUX")).thenReturn(Optional.empty());
        String csv = """
                model_code,name,year_from,year_to,body_type,fuel_type,displacement_cc,drive_type,transmission,doors
                TOYOTA.COROLLA,XEi 1.8,2020,2024,SEDAN,gasolina,1800,FWD,CVT,4
                TOYOTA.COROLLA,"GLi, 1.6",2018,,SEDAN,GASOLINA,1600,FWD,MANUAL,4
                TOYOTA.HILUX,SR,2019,,PICKUP,DIESEL,2400,4X4,MANUAL,4
                TOYOTA.COROLLA,SE,dos mil,,SEDAN,GASOLINA,,,,4
                TOYOTA.COROLLA,XEi 1.8,2020,2024,SEDAN,GASOLINA,1800,FWD,CVT,4
                TOYOTA.COROLLA,LE,2020
                """;

        CatalogViews.ImportReport report = service.importVersions(new CatalogRequests.ImportVersions(csv, false));

        assertEquals(6, report.rows());
        assertEquals(2, report.created());
        assertEquals(0, report.skipped());
        List<CatalogViews.ImportError> errors = report.errors();
        // Line 5 gives two problems on year_from: not a number, and then no year at all.
        assertEquals(5, errors.size());
        assertEquals(4, errors.get(0).line());
        assertEquals(CatalogCsvImportService.ERROR_MODEL, errors.get(0).code());
        assertEquals(5, errors.get(1).line());
        assertEquals("year_from", errors.get(1).field());
        assertEquals(CatalogCsvImportService.ERROR_INVALID, errors.get(1).code());
        assertEquals(5, errors.get(2).line());
        assertEquals(6, errors.get(3).line());
        assertEquals(CatalogCsvImportService.ERROR_DUPLICATE, errors.get(3).code());
        assertEquals(7, errors.get(4).line());
        assertEquals(CatalogCsvImportService.ERROR_FORMAT, errors.get(4).code());

        ArgumentCaptor<CatalogVersionRules.Draft> drafts = ArgumentCaptor.forClass(CatalogVersionRules.Draft.class);
        verify(adminService, org.mockito.Mockito.times(2)).newVersion(drafts.capture());
        assertEquals("GASOLINA", drafts.getAllValues().get(0).fuelType(), "closed lists in upper case");
        assertEquals("GLi, 1.6", drafts.getAllValues().get(1).name(), "a quoted field keeps its comma");
        assertNull(drafts.getAllValues().get(1).yearTo());
    }

    @Test
    void anExistingVersionIsSkippedAndADryRunWritesNothing() {
        when(modelRepository.findByIdOptional("TOYOTA.COROLLA")).thenReturn(Optional.of(corolla()));
        CatalogVersion existing = CatalogVersion.create("TOYOTA.COROLLA.2020.XEI", "TOYOTA.COROLLA", "XEi", 2020,
                null, null, null, null, null, null, null);
        when(versionRepository.findByIdOptional("TOYOTA.COROLLA.2020.XEI")).thenReturn(Optional.of(existing));
        String csv = """
                model_code,name,year_from,year_to,body_type,fuel_type,displacement_cc,drive_type,transmission,doors
                TOYOTA.COROLLA,XEi,2020,,,,,,,
                TOYOTA.COROLLA,SE,2021,,,,,,,
                """;

        CatalogViews.ImportReport report = service.importVersions(new CatalogRequests.ImportVersions(csv, true));

        assertEquals(true, report.dryRun());
        assertEquals(1, report.created());
        assertEquals(1, report.skipped());
        assertEquals(List.of(), report.errors());
        verify(adminService, never()).newVersion(any());
    }

    @Test
    void aFileWithoutTheHeaderIsRejected() {
        String csv = """
                TOYOTA.COROLLA,XEi,2020,,,,,,,
                """;
        InvalidRequestException exception = assertThrows(InvalidRequestException.class,
                () -> service.importVersions(new CatalogRequests.ImportVersions(csv, false)));
        assertEquals("CATALOG_CSV_INVALID", exception.getCode());
    }

    @Test
    void headerAcceptsTheByteOrderMarkAndAnyCase() {
        String header = String.valueOf((char) 0xFEFF)
                + "MODEL_CODE,Name,year_from,year_to,body_type,fuel_type,displacement_cc,drive_type,transmission,doors";
        assertEquals(CatalogCsvImportService.HEADER, CatalogCsvImportService.header(header));
    }

    @Test
    void splitLineHandlesQuotesAndRejectsAnOpenQuote() {
        String q = String.valueOf('"');
        // a,"b, c","d ""e""" gives a | b, c | d "e"
        String line = "a," + q + "b, c" + q + "," + q + "d " + q + q + "e" + q + q + q;
        assertEquals(List.of("a", "b, c", "d " + q + "e" + q), CatalogCsvImportService.splitLine(line));
        assertNull(CatalogCsvImportService.splitLine("a," + q + "b"));
        assertEquals(List.of("", ""), CatalogCsvImportService.splitLine(","));
    }
}
