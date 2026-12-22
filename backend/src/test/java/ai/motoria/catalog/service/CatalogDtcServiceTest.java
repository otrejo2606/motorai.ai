package ai.motoria.catalog.service;

import ai.motoria.catalog.domain.CatalogDtcCode;
import ai.motoria.catalog.domain.CatalogMake;
import ai.motoria.catalog.dto.DtcCatalogDtos;
import ai.motoria.catalog.repository.CatalogDtcCodeRepository;
import ai.motoria.catalog.repository.CatalogMakeRepository;
import ai.motoria.catalog.repository.CatalogObdMakeSettingRepository;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.port.DtcCatalogHit;
import ai.motoria.common.port.ObdProtocol;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-lectura-obd: catalog of trouble codes by make, resolution make then generic, OBD-I cut and CSV import. */
class CatalogDtcServiceTest {

    private static CatalogDtcCode generic(String code, String severity) {
        return CatalogDtcCode.create(ObdProtocol.OBD_II, null, null, null, code, null, "Generic " + code, severity,
                "Motoria (demo)");
    }

    private static CatalogDtcCode ofMake(ObdProtocol protocol, String make, Integer from, Integer to, String code,
                                         String description) {
        return CatalogDtcCode.create(protocol, make, from, to, code, null, description, "HIGH", "Motoria (demo)");
    }

    @Test
    void makeEntryWinsOverTheGenericOne() {
        Map<String, DtcCatalogHit> hits = CatalogDtcService.pick(List.of(
                        generic("P0300", "HIGH"),
                        ofMake(ObdProtocol.OBD_II, "MARCA-A", null, null, "P0300", "Make A"),
                        ofMake(ObdProtocol.OBD_II, "MARCA-B", null, null, "P0420", "Make B"),
                        generic("P0420", "MEDIUM")),
                ObdProtocol.OBD_II, "MARCA-A", 2015);

        assertEquals("Make A", hits.get("P0300").description());
        assertFalse(hits.get("P0300").generic());
        assertEquals("Generic P0420", hits.get("P0420").description());
        assertTrue(hits.get("P0420").generic());
    }

    @Test
    void yearRangeOfTheMakeIsRespectedAndARangedEntryWins() {
        List<CatalogDtcCode> entries = List.of(
                ofMake(ObdProtocol.OBD_II, "MARCA-A", null, null, "P1300", "All years"),
                ofMake(ObdProtocol.OBD_II, "MARCA-A", 2010, 2014, "P1300", "2010-2014"));

        assertEquals("2010-2014", CatalogDtcService.pick(entries, ObdProtocol.OBD_II, "MARCA-A", 2012).get("P1300").description());
        assertEquals("All years", CatalogDtcService.pick(entries, ObdProtocol.OBD_II, "MARCA-A", 2018).get("P1300").description());
    }

    @Test
    void obd1HasNoGenericCatalog() {
        Map<String, DtcCatalogHit> hits = CatalogDtcService.pick(List.of(
                        ofMake(ObdProtocol.OBD_I, "MARCA-A", 1988, 1995, "21", "Oxygen"),
                        ofMake(ObdProtocol.OBD_I, "MARCA-B", 1988, 1995, "13", "Other make"),
                        generic("P0300", "HIGH")),
                ObdProtocol.OBD_I, "MARCA-A", 1992);

        assertEquals(Set.of("21"), hits.keySet());
    }

    @Test
    void obdCutByYearWithAMakeOverride() {
        CatalogDtcService service = new CatalogDtcService();
        service.settingRepository = mock(CatalogObdMakeSettingRepository.class);
        when(service.settingRepository.findByIdOptional(any())).thenReturn(Optional.empty());

        assertEquals(ObdProtocol.OBD_I, CatalogDtcService.protocolByYear(1995, 1996));
        assertEquals(ObdProtocol.OBD_II, CatalogDtcService.protocolByYear(1996, 1996));
        assertEquals(ObdProtocol.OBD_II, service.protocolFor("MARCA-A", null));
        assertEquals(ObdProtocol.OBD_I, service.protocolFor("MARCA-A", 1990));
        assertEquals(ObdProtocol.OBD_II, service.protocolFor(null, 2001));
    }

    private static DtcCatalogDtos.DtcRow row(ObdProtocol protocol, String make, String code, String severity) {
        return new DtcCatalogDtos.DtcRow(protocol, make, null, null, code, null, "Descripcion", severity, "Fuente X");
    }

    @Test
    void rowChecks() {
        Set<String> makes = Set.of("MARCA-A");
        assertTrue(CatalogDtcService.check(row(ObdProtocol.OBD_II, null, "p0-300", null), makes).problems().isEmpty());
        assertEquals("P0300", CatalogDtcService.check(row(ObdProtocol.OBD_II, null, "P0300", null), makes).code());
        assertEquals(List.of("obd2Code"), CatalogDtcService.check(row(ObdProtocol.OBD_II, null, "X0300", null), makes).problems());
        assertEquals(List.of("makeRequired"), CatalogDtcService.check(row(ObdProtocol.OBD_I, null, "21", null), makes).problems());
        assertEquals(List.of("obd1Code"), CatalogDtcService.check(row(ObdProtocol.OBD_I, "MARCA-A", "P0300", null), makes).problems());
        assertEquals(List.of("makeUnknown", "severity"), CatalogDtcService.check(row(ObdProtocol.OBD_II, "MARCA-Z", "P1300", "GRAVE"), makes).problems());
        assertEquals(List.of("years", "system"), CatalogDtcService.check(new DtcCatalogDtos.DtcRow(ObdProtocol.OBD_I, "marca-a", 1995, 1990, "21",
                "MOTOR", "D", null, "F"), makes).problems());
    }

    @Test
    void importIsAllOrNothingWithTheRowNumbers() {
        CatalogDtcService service = service();
        when(service.makeRepository.listByCodes(anyCollection())).thenReturn(List.of());

        InvalidRequestException exception = assertThrows(InvalidRequestException.class, () -> service.importAll(
                new DtcCatalogDtos.ImportDtcCodes(List.of(
                        row(ObdProtocol.OBD_II, null, "P0300", null),
                        row(ObdProtocol.OBD_II, "MARCA-Z", "P1300", null),
                        row(ObdProtocol.OBD_II, null, "P0300", null)), null)));
        assertEquals(List.of("row 2: makeUnknown", "row 3: duplicate"), exception.getDetails());
        verify(service.dtcRepository, times(0)).persist(any(CatalogDtcCode.class));
    }

    @Test
    void importReplacesTheSourceAndUpsertsByKey() {
        CatalogDtcService service = service();
        when(service.makeRepository.listByCodes(anyCollection()))
                .thenReturn(List.of(CatalogMake.create("MARCA-A", "Marca A", "AUTOMOVIL")));
        CatalogDtcCode kept = generic("P0300", "HIGH");
        CatalogDtcCode dropped = generic("P0420", "MEDIUM");
        when(service.dtcRepository.listActiveBySource("Fuente X")).thenReturn(List.of(kept, dropped));
        when(service.dtcRepository.findByKey(any(), any(), any(), any(), any())).thenReturn(Optional.empty());
        when(service.dtcRepository.findByKey(ObdProtocol.OBD_II, null, "P0300", null, null)).thenReturn(Optional.of(kept));

        DtcCatalogDtos.ImportResult result = service.importAll(new DtcCatalogDtos.ImportDtcCodes(List.of(
                row(ObdProtocol.OBD_II, null, "P0300", "LOW"),
                row(ObdProtocol.OBD_I, "MARCA-A", "21", null)), "Fuente X"));

        assertEquals(1, result.created());
        assertEquals(1, result.updated());
        assertTrue(kept.isActive());
        assertEquals("LOW", kept.getSeverity());
        assertFalse(dropped.isActive());
        verify(service.dtcRepository).persist(any(CatalogDtcCode.class));
    }

    private static CatalogDtcService service() {
        CatalogDtcService service = new CatalogDtcService();
        service.dtcRepository = mock(CatalogDtcCodeRepository.class);
        service.makeRepository = mock(CatalogMakeRepository.class);
        service.settingRepository = mock(CatalogObdMakeSettingRepository.class);
        return service;
    }
}
