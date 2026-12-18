package ai.motoria.ai.service;

import ai.motoria.ai.domain.ReferencePrice;
import ai.motoria.ai.dto.PricingRequests;
import ai.motoria.ai.dto.PricingViews;
import ai.motoria.ai.exception.AiErrorCodes;
import ai.motoria.ai.repository.ReferencePriceRepository;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.port.CatalogMatch;
import ai.motoria.common.port.CatalogPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Bulk load of reference prices (CSV import of the backoffice): all rows or none, row problems reported with their
 * number, and the replacement of the previous load of the same source.
 */
class ReferencePriceImportTest {

    private ReferencePriceService service;
    private ReferencePriceRepository repository;
    private CatalogPort catalogPort;

    @BeforeEach
    void setUp() {
        repository = mock(ReferencePriceRepository.class);
        catalogPort = mock(CatalogPort.class);
        PricingSettings settings = new PricingSettings();
        settings.country = "CR";
        service = new ReferencePriceService();
        service.referencePriceRepository = repository;
        service.catalogPort = catalogPort;
        service.settings = settings;
    }

    private static PricingRequests.CreateReferencePrice row(String model, Integer mileageMin, Integer mileageMax,
                                                            String catalogModelCode) {
        return new PricingRequests.CreateReferencePrice(null, "Toyota", model, 2020, null, mileageMin, mileageMax,
                new BigDecimal("15000000"), "CRC", "Lista agencia 2026-12", LocalDate.of(2026, 11, 30),
                LocalDate.of(2026, 12, 1), LocalDate.of(2027, 2, 28), null, catalogModelCode, null);
    }

    private static ReferencePrice previous(String model) {
        return ReferencePrice.load("CR", "Toyota", model, 2019, null, null, null, new BigDecimal("14000000"), "CRC",
                "Lista agencia", LocalDate.of(2026, 10, 31), LocalDate.of(2026, 11, 1), LocalDate.of(2027, 1, 31),
                null);
    }

    @SuppressWarnings("unchecked")
    private List<ReferencePrice> persisted() {
        ArgumentCaptor<Iterable<ReferencePrice>> captor = ArgumentCaptor.forClass(Iterable.class);
        verify(repository).persist(captor.capture());
        List<ReferencePrice> references = new ArrayList<>();
        captor.getValue().forEach(references::add);
        return references;
    }

    @Test
    void shouldCreateEveryRow() {
        PricingViews.ImportResult result = service.importAll(new PricingRequests.ImportReferencePrices(
                List.of(row("RAV4", null, null, null), row("Corolla", 0, 50000, null), row("Hilux", null, null, null)),
                null));

        assertEquals(3, result.created());
        assertEquals(0, result.deactivated());
        assertTrue(result.errors().isEmpty());
        List<ReferencePrice> references = persisted();
        assertEquals(List.of("RAV4", "Corolla", "Hilux"), references.stream().map(ReferencePrice::getModel).toList());
        assertTrue(references.stream().allMatch(reference -> "CR".equals(reference.getCountryCode())));
        verify(repository, never()).listActiveBySource(anyString(), anyString());
    }

    @Test
    void anInvalidRowShouldLoadNothingAndBeReportedWithItsNumber() {
        InvalidRequestException error = assertThrows(InvalidRequestException.class, () -> service.importAll(
                new PricingRequests.ImportReferencePrices(List.of(row("RAV4", null, null, null),
                        row("Corolla", 50000, 10000, null), row("Hilux", 10000, null, null)), "Lista agencia")));

        assertEquals(AiErrorCodes.REFERENCE_PRICE_IMPORT_INVALID, error.getCode());
        assertEquals(List.of("row 2: mileageRange", "row 3: mileageRange"), error.getDetails());
        verify(repository, never()).persist(anyIterable());
        verify(repository, never()).persist(any(ReferencePrice.class));
        verify(repository, never()).listActiveBySource(anyString(), anyString());
    }

    @Test
    void aCatalogFailureShouldBeAProblemOfItsRow() {
        when(catalogPort.checkSelection("TOYOTA", "TOYOTA.RAV4", null, 2020))
                .thenReturn(new CatalogMatch("TOYOTA", "TOYOTA.RAV4", null));
        when(catalogPort.checkSelection("TOYOTA", "TOYOTA.NOPE", null, 2020))
                .thenThrow(new InvalidRequestException("CATALOG_SELECTION_INVALID", "Not in the catalog"));

        InvalidRequestException error = assertThrows(InvalidRequestException.class, () -> service.importAll(
                new PricingRequests.ImportReferencePrices(List.of(row("RAV4", null, null, "TOYOTA.RAV4"),
                        row("Nope", null, null, "TOYOTA.NOPE")), null)));

        assertEquals(AiErrorCodes.REFERENCE_PRICE_IMPORT_INVALID, error.getCode());
        assertEquals(List.of("row 2: " + ReferencePriceService.CATALOG_PROBLEM), error.getDetails());
        verify(repository, never()).persist(anyIterable());
    }

    @Test
    void replaceSourceShouldRetireThePreviousActiveLoadOfThatSource() {
        ReferencePrice oldRav4 = previous("RAV4");
        ReferencePrice oldCorolla = previous("Corolla");
        when(repository.listActiveBySource("CR", "Lista agencia")).thenReturn(List.of(oldRav4, oldCorolla));

        PricingViews.ImportResult result = service.importAll(new PricingRequests.ImportReferencePrices(
                List.of(row("RAV4", null, null, null), row("Corolla", null, null, null)), "  Lista agencia "));

        assertEquals(2, result.created());
        assertEquals(2, result.deactivated());
        assertFalse(oldRav4.isActive());
        assertFalse(oldCorolla.isActive());
        assertEquals(2, persisted().size());
        verify(repository).listActiveBySource(eq("CR"), eq("Lista agencia"));
    }
}
