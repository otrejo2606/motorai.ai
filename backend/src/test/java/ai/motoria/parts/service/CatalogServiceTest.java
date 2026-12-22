package ai.motoria.parts.service;

import ai.motoria.common.port.GarageVehiclesPort;
import ai.motoria.common.port.TiveDefectSignalPort;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.parts.domain.PartCategory;
import ai.motoria.parts.domain.PartOffer;
import ai.motoria.parts.domain.PartsStore;
import ai.motoria.parts.domain.PartsTestData;
import ai.motoria.parts.domain.StoreKind;
import ai.motoria.parts.domain.VehicleFit;
import ai.motoria.parts.dto.PartsViews;
import ai.motoria.parts.repository.PartBrandRepository;
import ai.motoria.parts.repository.PartOfferRepository;
import ai.motoria.parts.repository.PartsOrderRepository;
import ai.motoria.parts.repository.PartsStoreRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** add-marketplace-accesorios: search of a category with «Compatible con su carro» and the TIVE warnings. */
class CatalogServiceTest {

    private final CatalogService service = new CatalogService();
    private final UUID buyer = UUID.randomUUID();
    private final UUID carId = UUID.randomUUID();
    private PartOffer outlander;
    private PartOffer universal;
    private PartOffer corolla;

    @BeforeEach
    void setUp() {
        service.offers = mock(PartOfferRepository.class);
        service.brands = mock(PartBrandRepository.class);
        service.stores = mock(PartsStoreRepository.class);
        service.orders = mock(PartsOrderRepository.class);
        service.garage = mock(GarageVehiclesPort.class);
        service.tive = mock(TiveDefectSignalPort.class);
        service.categoryService = mock(CategoryService.class);
        service.currentUser = mock(CurrentUser.class);
        service.settings = PartsSettings.of(new BigDecimal("10"), PartsSettings.CommissionBase.PRODUCTS,
                BigDecimal.valueOf(30_000));
        PartsStore store = PartsStore.apply(UUID.randomUUID(), new PartsStore.Profile("Accesorios de ejemplo",
                "Ejemplo SA", "3101000002", StoreKind.ACCESSORIES, "SAN_JOSE", "Escazú", "Calle 2", "2222-0001",
                "a@example.cr", null));
        store.approve(null, "bo", Instant.now());
        outlander = PartsTestData.item(store.getId(), "audio", 120_000, false,
                List.of(new VehicleFit("MITSUBISHI", "MITSUBISHI.OUTLANDER", 2013, 2021)));
        universal = PartsTestData.item(store.getId(), "audio", 30_000, true, List.of());
        corolla = PartsTestData.item(store.getId(), "audio", 60_000, false,
                List.of(new VehicleFit("TOYOTA", "TOYOTA.COROLLA", 2014, 2019)));
        when(service.offers.active(anyCollection())).thenReturn(List.of(outlander, universal, corolla));
        when(service.stores.byIds(anyList())).thenReturn(List.of(store));
        when(service.brands.all()).thenReturn(List.of());
        when(service.orders.soldSince(any())).thenReturn(Map.of());
        when(service.categoryService.directory()).thenReturn(new CategoryDirectory(List.of(
                PartCategory.create("audio", new PartCategory.Data(null, "Audio y multimedia", "Audio", "audio", 70,
                        true, true, false, List.of("NEW"), null, List.of(), null)),
                PartCategory.create("llantas", new PartCategory.Data(null, "Llantas", "Tires", "tire", 10, true, true,
                        true, List.of("NEW"), null, List.of(), "8.,llanta")),
                PartCategory.create("frenos", new PartCategory.Data(null, "Frenos", "Brakes", "brake", 50, true, true,
                        false, List.of("NEW"), null, List.of(), "fren")))));
        when(service.categoryService.catalogNames(any())).thenReturn(Map.of());
        when(service.currentUser.optionalId()).thenReturn(Optional.of(buyer));
        when(service.garage.carsOf(buyer)).thenReturn(List.of(new GarageVehiclesPort.GarageVehicle(carId,
                "Mitsubishi Outlander 2016", "MITSUBISHI", "MITSUBISHI.OUTLANDER", "Mitsubishi", "Outlander", 2016,
                "DEMO001", "225/55R18")));
    }

    private ProductQuery query(boolean compatibleOnly) {
        return new ProductQuery("audio", null, null, carId, null, null, null, compatibleOnly, Set.of(), Set.of(),
                Set.of(), Set.of(), Set.of(), false, Map.of(), null, null, null, 0, 24);
    }

    @Test
    void compatibleFirstAndMarkedOnTheCard() {
        PartsViews.Search result = service.search(query(false));
        assertEquals(3, result.total());
        assertEquals("Mitsubishi Outlander 2016", result.carTitle());
        assertEquals(universal.getId(), result.items().get(0).id(), "compatible products first, cheapest first");
        assertEquals(outlander.getId(), result.items().get(1).id());
        assertFalse(result.items().get(2).compatible());
        assertEquals(List.of(new PartsViews.Facet("COMPATIBLE", 2), new PartsViews.Facet("UNIVERSAL", 1)),
                result.facets().compat());
    }

    @Test
    void onlyCompatible() {
        PartsViews.Search result = service.search(query(true));
        assertEquals(2, result.total());
        assertTrue(result.items().stream().allMatch(PartsViews.Offer::compatible));
    }

    @Test
    void theDefectsOfTheCardPointToTheirCategories() {
        TiveDefectSignalPort.DefectSignal signal = new TiveDefectSignalPort.DefectSignal(UUID.randomUUID(),
                LocalDate.of(2026, 11, 5), "MITSUBISHI", "OUTLANDER", "GLS", 2016, List.of(
                new TiveDefectSignalPort.Defect("8.3", "Llantas", "(8.3.4) Desgaste anormal - 2º Eje", "LEVE"),
                new TiveDefectSignalPort.Defect("6.2", "Frenos", "Desequilibrio de frenado", "GRAVE"),
                new TiveDefectSignalPort.Defect("18.1", "Otros", "Tapicería", "LEVE")));
        List<PartsViews.Alert> alerts = CatalogService.alerts(signal, service.categoryService.directory());
        assertEquals(List.of("llantas", "frenos"), alerts.stream().map(PartsViews.Alert::category).toList());
        assertEquals("8.3", alerts.get(0).defects().get(0).code());
    }

    @Test
    void textSearchLooksAtCategoryAndAttributes() {
        CategoryDirectory directory = service.categoryService.directory();
        assertTrue(CatalogService.matchesText(outlander, "audio linea", Map.of(), directory));
        assertFalse(CatalogService.matchesText(outlander, "bateria", Map.of(), directory));
    }
}
