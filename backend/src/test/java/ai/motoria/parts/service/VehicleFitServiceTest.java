package ai.motoria.parts.service;

import ai.motoria.common.domain.TireSize;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.GarageVehiclesPort;
import ai.motoria.common.port.ListingMarketPort;
import ai.motoria.common.port.MarketListing;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.parts.domain.DriveRequirement;
import ai.motoria.parts.domain.FitStatus;
import ai.motoria.parts.domain.OfferData;
import ai.motoria.parts.domain.PartCategory;
import ai.motoria.parts.domain.PartOffer;
import ai.motoria.parts.domain.PartsKit;
import ai.motoria.parts.domain.PartsStore;
import ai.motoria.parts.domain.PartsTestData;
import ai.motoria.parts.domain.ProductCondition;
import ai.motoria.parts.domain.StoreKind;
import ai.motoria.parts.domain.TireSpec;
import ai.motoria.parts.domain.TireUsage;
import ai.motoria.parts.domain.VehicleFit;
import ai.motoria.parts.domain.WheelSpec;
import ai.motoria.parts.dto.FitViews;
import ai.motoria.parts.repository.PartBrandRepository;
import ai.motoria.parts.repository.PartOfferRepository;
import ai.motoria.parts.repository.PartsKitRepository;
import ai.motoria.parts.repository.PartsStoreRepository;
import ai.motoria.parts.repository.TireFitmentRepository;
import ai.motoria.parts.repository.WheelSpecRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** add-accesorios-compatibles: profile of the vehicle, sections, access and kits of «Accesorios para su carro». */
class VehicleFitServiceTest {

    private static final String MAKE = "MITSUBISHI";
    private static final String MODEL = "MITSUBISHI.MONTERO-SPORT";
    private final VehicleFitService service = new VehicleFitService();
    private final UUID buyer = UUID.randomUUID();
    private final UUID carId = UUID.randomUUID();
    private final UUID listingId = UUID.randomUUID();
    private PartsStore store;
    private PartOffer allTerrain;
    private PartOffer mudTerrain;
    private PartOffer otherSize;
    private PartOffer wheelOk;
    private PartOffer wheelBad;
    private PartOffer snorkel;
    private PartOffer undeclared;
    private PartOffer corollaMats;

    @BeforeEach
    void setUp() {
        service.offers = mock(PartOfferRepository.class);
        service.brands = mock(PartBrandRepository.class);
        service.stores = mock(PartsStoreRepository.class);
        service.kits = mock(PartsKitRepository.class);
        service.wheelSpecs = mock(WheelSpecRepository.class);
        service.fitments = mock(TireFitmentRepository.class);
        service.garage = mock(GarageVehiclesPort.class);
        service.listingMarket = mock(ListingMarketPort.class);
        service.categoryService = mock(CategoryService.class);
        service.currentUser = mock(CurrentUser.class);
        service.settings = PartsSettings.of(new BigDecimal("10"), PartsSettings.CommissionBase.PRODUCTS,
                BigDecimal.valueOf(30_000));
        store = PartsStore.apply(UUID.randomUUID(), new PartsStore.Profile("Tienda 4x4 de ejemplo", "Ejemplo SA",
                "3101000002", StoreKind.ACCESSORIES, "ALAJUELA", "Alajuela", "Calle 2", "2222-0001", "a@example.cr",
                null));
        store.approve(null, "bo", Instant.now());
        allTerrain = tire(265, 65, 17, 118_500);
        mudTerrain = tire(265, 70, 17, 142_000);
        otherSize = tire(205, 55, 16, 45_000);
        wheelOk = wheel("6x139.7", "106.1", 96_000);
        wheelBad = wheel("5x114.3", "73.1", 88_000);
        snorkel = PartsTestData.item(store.getId(), "off-road", 189_000, false,
                List.of(new VehicleFit(MAKE, MODEL, 2009, 2015)));
        snorkel.requirements(DriveRequirement.FOUR_BY_FOUR, List.of(), null);
        undeclared = PartsTestData.item(store.getId(), "interior", 12_000, false, List.of());
        corollaMats = PartsTestData.item(store.getId(), "interior", 30_000, false,
                List.of(new VehicleFit("TOYOTA", "TOYOTA.COROLLA", null, null)));
        when(service.offers.allActive()).thenReturn(List.of(allTerrain, mudTerrain, otherSize, wheelOk, wheelBad,
                snorkel, undeclared, corollaMats));
        when(service.stores.byIds(anyList())).thenReturn(List.of(store));
        when(service.brands.all()).thenReturn(List.of());
        when(service.kits.active()).thenReturn(List.of());
        when(service.categoryService.directory()).thenReturn(new CategoryDirectory(List.of(
                category("llantas", true), category("aros", false), category("off-road", false),
                category("interior", false))));
        when(service.categoryService.catalogNames(any())).thenReturn(Map.of());
        when(service.categoryService.names(anyCollection())).thenReturn(Map.of(MAKE, "Mitsubishi", MODEL,
                "Montero Sport"));
        when(service.wheelSpecs.find(eq(MAKE), eq(MODEL), any())).thenReturn(Optional.of(WheelSpec.create(
                new WheelSpec.Data(MAKE, MODEL, 2009, 2015, "6x139.7", new BigDecimal("67.1"), 10, 46, "FOUR_WD",
                        "SUV", "265/65R17"))));
        when(service.fitments.sizeFor(any(), any(), any())).thenReturn(Optional.empty());
        when(service.currentUser.id()).thenReturn(buyer);
        when(service.garage.carsOf(buyer)).thenReturn(List.of(new GarageVehiclesPort.GarageVehicle(carId,
                "Montero", MAKE, MODEL, "Mitsubishi", "Montero Sport", 2014, "PLACA123", null)));
    }

    private static PartCategory category(String code, boolean tires) {
        return PartCategory.create(code, new PartCategory.Data(null, code, code, "car", 10, true, true, tires,
                List.of("NEW"), null, List.of(), null));
    }

    private PartOffer tire(int width, int profile, int rim, int price) {
        return PartOffer.create(store.getId(), new OfferData("llantas", ProductCondition.NEW, UUID.randomUUID(),
                "Terrain", null, TireSpec.of(new TireSize(width, profile, rim), 112, "T", TireUsage.AT, 2026, 2026),
                Map.of(), true, List.of(), List.of(), null, BigDecimal.valueOf(price), 10, true, true, false, null,
                null, null, "SAN_JOSE", "Escazú", null));
    }

    private PartOffer wheel(String pattern, String bore, int price) {
        return PartOffer.create(store.getId(), PartsTestData.product("aros", ProductCondition.NEW, UUID.randomUUID(),
                price, false, List.of(), Map.of("rimDiameter", "17", "boltPattern", pattern, "centerBore", bore)));
    }

    private static MarketListing listing(UUID id, String status) {
        return new MarketListing(id, status, "CR", "CAR", "Mitsubishi Montero Sport 2014", "Mitsubishi",
                "Montero Sport", 2014, 121_000, BigDecimal.valueOf(15_800_000), "CRC", "SUV", "DIESEL", "AUTOMATIC",
                "FOUR_WD", "PRIVATE", "GUANACASTE", 5, 7, 2500, "LOCAL", "VERY_GOOD", true, true, false, "HIGH",
                List.of(), null, 0, null, false, "https://cdn.example/montero.jpg", Instant.now(), Instant.now(), null,
                null);
    }

    private static VehicleFitService.Paging all() {
        return new VehicleFitService.Paging(null, 0, 8);
    }

    private static FitViews.Section section(FitViews.ForVehicle result, String code) {
        return result.sections().stream().filter(one -> one.code().equals(code)).findFirst().orElseThrow();
    }

    @Test
    void aGarageCarGetsItsProfileWithoutPlateNorId() throws Exception {
        FitViews.ForVehicle result = service.forGarageCar(carId, null, null, all());
        FitViews.Profile profile = result.profile();
        assertEquals("Mitsubishi Montero Sport 2014", profile.title());
        assertEquals("FOUR_WD", profile.drivetrain());
        assertEquals("SPEC", profile.sources().drivetrain());
        assertEquals("265/65R17", profile.tireSize());
        assertEquals("SPEC", profile.sources().tire());
        assertEquals("6x139.7", profile.boltPattern());
        String json = new ObjectMapper().registerModule(new JavaTimeModule()).writeValueAsString(result);
        assertFalse(json.contains("PLACA123"), "never the plate");
        assertFalse(json.contains(carId.toString()), "never the garage car id");
    }

    @Test
    void anotherPersonsCarIsNotFound() {
        assertThrows(NotFoundException.class, () -> service.forGarageCar(UUID.randomUUID(), null, null, all()));
    }

    @Test
    void aListingMustBePublished() {
        when(service.listingMarket.findListing(listingId)).thenReturn(Optional.of(listing(listingId, "SOLD")));
        assertThrows(NotFoundException.class, () -> service.forListing(listingId, all()));
        UUID missing = UUID.randomUUID();
        when(service.listingMarket.findListing(missing)).thenReturn(Optional.empty());
        assertThrows(NotFoundException.class, () -> service.forListing(missing, all()));
    }

    @Test
    void aPublishedListingTakesItsTractionAndBodyAndDerivesTheModelCode() {
        when(service.listingMarket.findListing(listingId)).thenReturn(Optional.of(listing(listingId, "PUBLISHED")));
        FitViews.ForVehicle result = service.forListing(listingId, all());
        assertEquals(MODEL, result.profile().modelCode(), "derived from the names with the catalog rule");
        assertEquals("LISTING", result.profile().sources().drivetrain());
        assertEquals("LISTING", result.profile().sources().body());
        assertEquals("https://cdn.example/montero.jpg", result.profile().photoUrl());
    }

    @Test
    void sectionsListWhatFitsFirstAndTheWheelsThatTeachThePattern() {
        FitViews.ForVehicle result = service.forGarageCar(carId, null, null, all());
        FitViews.Section tires = section(result, "llantas");
        assertEquals(2, tires.count());
        assertEquals(List.of(allTerrain.getId(), mudTerrain.getId()),
                tires.items().stream().map(item -> item.offer().id()).toList());
        assertEquals(FitStatus.FITS, tires.items().get(0).status());
        assertEquals(FitStatus.FITS_WITH_NOTE, tires.items().get(1).status());
        FitViews.Section wheels = section(result, "aros");
        assertEquals(1, wheels.count());
        assertEquals(FitStatus.FITS_WITH_NOTE, wheels.items().get(0).status(), "center ring");
        assertEquals(List.of(wheelBad.getId()), wheels.noFit().stream().map(item -> item.offer().id()).toList());
        assertEquals(FitStatus.NO_FIT, wheels.noFit().get(0).status());
        assertEquals(1, section(result, "offroad").count());
        assertTrue(result.sections().stream().noneMatch(one -> one.code().equals("interior")),
                "undeclared and other-model products are not listed");
        assertEquals(4, result.total());
    }

    @Test
    void oneSectionIsPaged() {
        FitViews.ForVehicle result = service.forGarageCar(carId, null, null,
                new VehicleFitService.Paging("llantas", 1, 1));
        assertEquals(1, result.sections().size());
        assertEquals(mudTerrain.getId(), result.sections().get(0).items().get(0).offer().id());
        assertEquals(2, result.sections().get(0).total());
    }

    @Test
    void theOwnerMaySayTheTraction() {
        FitViews.ForVehicle result = service.forGarageCar(carId, "FWD", null, all());
        assertEquals("MANUAL", result.profile().sources().drivetrain());
        assertTrue(result.sections().stream().noneMatch(one -> one.code().equals("offroad")));
        assertThrows(InvalidRequestException.class, () -> service.forGarageCar(carId, "6X6", null, all()));
    }

    @Test
    void aManualVehicleIsChecked() {
        assertThrows(InvalidRequestException.class, () -> service.forManual(new VehicleFitService.Manual(MAKE,
                "TOYOTA.COROLLA", 2014, null, null, null), all()));
        assertThrows(InvalidRequestException.class, () -> service.forManual(new VehicleFitService.Manual(MAKE,
                MODEL, 2014, null, null, "265/99R17"), all()));
        FitViews.ForVehicle result = service.forManual(new VehicleFitService.Manual("mitsubishi", MODEL.toLowerCase(),
                2014, null, null, null), all());
        assertEquals("MANUAL", result.profile().source());
        assertEquals(MODEL, result.profile().modelCode());
    }

    @Test
    void aKitIsShownOnlyWhenEveryItemIsAvailableAndFits() {
        PartsKit kit = PartsKit.create(new PartsKit.Data("Kit Aventura 4x4", "Tres tiendas", new BigDecimal("10"),
                true, DriveRequirement.FOUR_BY_FOUR, List.of(), null, null, null, null,
                List.of(new PartsKit.Item(snorkel.getId(), 1), new PartsKit.Item(allTerrain.getId(), 4)), 10));
        when(service.kits.active()).thenReturn(List.of(kit));
        FitViews.ForVehicle result = service.forGarageCar(carId, null, null, all());
        assertEquals(1, result.kits().size());
        FitViews.Kit shown = result.kits().get(0);
        assertEquals(new BigDecimal("663000"), shown.listTotal(), "189 000 + 4 × 118 500");
        assertEquals(new BigDecimal("66300"), shown.discount());
        assertEquals(new BigDecimal("596700"), shown.total());
        assertEquals(1, shown.stores());

        // A car without 4x4 is not the target.
        assertTrue(service.forGarageCar(carId, "RWD", null, all()).kits().isEmpty());
        // An item that does not fit hides the kit.
        PartsKit withWrongWheel = PartsKit.create(new PartsKit.Data("Aros", null, BigDecimal.ZERO, true, null,
                List.of(), null, null, null, null, List.of(new PartsKit.Item(wheelBad.getId(), 4)), 10));
        when(service.kits.active()).thenReturn(List.of(withWrongWheel));
        assertTrue(service.forGarageCar(carId, null, null, all()).kits().isEmpty());
        // Not enough stock hides the kit.
        PartsKit tooMany = PartsKit.create(new PartsKit.Data("Llantas", null, BigDecimal.ZERO, true, null, List.of(),
                null, null, null, null, List.of(new PartsKit.Item(allTerrain.getId(), 20)), 10));
        when(service.kits.active()).thenReturn(List.of(tooMany));
        assertTrue(service.forGarageCar(carId, null, null, all()).kits().isEmpty());
    }

    @Test
    void codesFollowTheCatalogRule() {
        assertEquals("MITSUBISHI.MONTERO-SPORT", VehicleFitService.modelCode("MITSUBISHI", "Montero Sport"));
        assertEquals("CITROEN", VehicleFitService.makeCode("Citroën"));
        assertEquals("MERCEDES-BENZ.CLASE-C", VehicleFitService.modelCode("MERCEDES-BENZ", " Clase C "));
    }
}
