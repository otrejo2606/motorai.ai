package ai.motoria.vehiclereport.service;

import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.GarageVehiclesPort;
import ai.motoria.common.port.ListingTrustSealPort;
import ai.motoria.common.port.VehicleInspectionHistoryPort;
import ai.motoria.common.port.VehicleInspectionHistoryPort.InspectionRecord;
import ai.motoria.common.port.VehicleInspectionHistoryPort.OdometerPoint;
import ai.motoria.common.port.VehicleListingHistoryPort;
import ai.motoria.common.port.VehicleListingHistoryPort.ListingRecord;
import ai.motoria.common.port.VehiclePricingPort;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleRegistryReportPort;
import ai.motoria.common.port.VehicleRegistryReportPort.Attribute;
import ai.motoria.common.port.VehicleRegistryReportPort.Encumbrance;
import ai.motoria.common.port.VehicleRegistryReportPort.Extra;
import ai.motoria.common.port.VehicleRegistryReportPort.RegistryReport;
import ai.motoria.common.port.VerificationReportPort;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.vehiclereport.domain.SectionStatus;
import ai.motoria.vehiclereport.dto.VehicleReportViews;
import ai.motoria.vehiclereport.exception.VehicleReportErrorCodes;
import ai.motoria.vehiclereport.integration.UsHistoryProvider;
import ai.motoria.vehiclereport.integration.VinData;
import ai.motoria.vehiclereport.service.VinInsightService.State;
import ai.motoria.vehiclereport.service.VinInsightService.VinInsight;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.inject.Instance;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-informe-vehiculo: the report composes the existing sources, each section says whether it is DISPONIBLE, SIN_DATOS
 * or NO_CONSULTADO, and each door keeps the access rule of the function it comes from (another person's listing draft,
 * order or car is a 404; a visitor never gets the plate, the VIN nor the text of the annotations).
 */
class VehicleReportServiceTest {

    private static final String VIN = "1HGCM82633A004352";
    private static final Instant CHECKED = Instant.parse("2026-11-20T15:00:00Z");

    private final CurrentUser currentUser = mock(CurrentUser.class);
    private final VehicleListingHistoryPort listings = mock(VehicleListingHistoryPort.class);
    private final VehicleRegistryReportPort registryReports = mock(VehicleRegistryReportPort.class);
    private final VehicleRegistryPort registry = mock(VehicleRegistryPort.class);
    private final VehicleInspectionHistoryPort inspections = mock(VehicleInspectionHistoryPort.class);
    private final VehiclePricingPort pricing = mock(VehiclePricingPort.class);
    private final ListingTrustSealPort seals = mock(ListingTrustSealPort.class);
    private final VerificationReportPort verifications = mock(VerificationReportPort.class);
    private final GarageVehiclesPort garage = mock(GarageVehiclesPort.class);
    private final VinInsightService vinInsights = mock(VinInsightService.class);
    @SuppressWarnings("unchecked")
    private final Instance<UsHistoryProvider> usHistory = mock(Instance.class);

    private final UUID seller = UUID.randomUUID();
    private final UUID stranger = UUID.randomUUID();
    private final UUID vehicleId = UUID.randomUUID();
    private VehicleReportService service;

    @BeforeEach
    void setUp() {
        service = new VehicleReportService();
        service.currentUser = currentUser;
        service.settings = new VehicleReportSettings();
        service.listingHistoryPort = listings;
        service.registryReportPort = registryReports;
        service.vehicleRegistryPort = registry;
        service.inspectionHistoryPort = inspections;
        service.pricingPort = pricing;
        service.trustSealPort = seals;
        service.verificationReportPort = verifications;
        service.garageVehiclesPort = garage;
        service.vinInsightService = vinInsights;
        service.usHistoryProviders = usHistory;
        HealthyMileageService healthy = new HealthyMileageService();
        healthy.listingHistoryPort = listings;
        healthy.settings = service.settings;
        service.healthyMileageService = healthy;

        when(usHistory.isUnsatisfied()).thenReturn(true);
        when(currentUser.optionalId()).thenReturn(Optional.empty());
        when(currentUser.isBackoffice()).thenReturn(false);
        when(listings.mileageSamples(anyString())).thenReturn(List.of());
        when(inspections.completedByVehicle(any())).thenReturn(List.of());
        when(inspections.measuredOdometer(any())).thenReturn(List.of());
        when(inspections.latestTechnicalReview(any(), anyList())).thenReturn(Optional.empty());
        when(pricing.fairPrice(any())).thenReturn(Optional.empty());
        when(pricing.runningCost(any(), any(), any(), any())).thenReturn(Optional.empty());
        when(seals.find(any())).thenReturn(Optional.empty());
        when(vinInsights.insight(any())).thenAnswer(invocation -> {
            String vin = invocation.getArgument(0);
            return new VinInsight(vin == null ? State.NO_VIN : State.DISABLED, vin, null, null, null, null,
                    List.of());
        });
    }

    // ---------- Fixtures ----------

    private ListingRecord listing(UUID id, UUID sellerId, String status, String published, int mileage, String price) {
        Instant publishedAt = published == null ? null : Instant.parse(published + "T12:00:00Z");
        return new ListingRecord(id, "MOT-" + id.toString().substring(0, 4), sellerId, vehicleId, "CR", status, "CAR",
                "SUV", "Hyundai", "Tucson", 2019, mileage, new BigDecimal(price), "CRC", null, null, true, null, 7,
                Instant.parse("2024-01-01T00:00:00Z"), publishedAt, null, Instant.parse("2026-12-01T00:00:00Z"));
    }

    private ListingRecord published(UUID id) {
        return listing(id, seller, "PUBLISHED", "2026-11-01", 96000, "11500000");
    }

    private RegistryReport registryReport(String status, List<Encumbrance> encumbrances, List<Extra> extras) {
        return new RegistryReport(vehicleId, "CR", "BCD123", status, "AGREEMENT", CHECKED, !encumbrances.isEmpty(),
                List.of(new Attribute("BRAND", "HYUNDAI", true), new Attribute("MODEL", "TUCSON", true),
                        new Attribute("YEAR", "2019", true), new Attribute("VIN", VIN, false),
                        new Attribute("ENGINE_NUMBER", "G4NA123456", false)),
                encumbrances, extras);
    }

    private UUID givenPublishedListing(RegistryReport report) {
        UUID id = UUID.randomUUID();
        ListingRecord record = published(id);
        when(listings.findListing(id)).thenReturn(Optional.of(record));
        when(listings.listByVehicle(vehicleId)).thenReturn(List.of(record));
        when(registryReports.find(vehicleId)).thenReturn(Optional.ofNullable(report));
        return id;
    }

    private void givenDecodedVin(List<VinData.Recall> recalls, String provider) {
        VinData.Decoded decoded = new VinData.Decoded("HONDA", "Accord", 2003, "AMERICAN HONDA", "PASSENGER CAR",
                "Coupe", null, null, "UNITED STATES (USA)", null, "Gasoline", "3.0", "6", null, "Automatic", null,
                "2", null);
        when(vinInsights.insight(VIN)).thenReturn(new VinInsight(State.DECODED, VIN, provider, CHECKED, decoded,
                VinData.RecallsOutcome.FOUND, recalls));
    }

    private static VinData.Recall recall() {
        return new VinData.Recall("19V182000", LocalDate.of(2019, 3, 6), "AIR BAGS", "summary", "consequence",
                "remedy", "Honda", false, false);
    }

    private NotFoundException assertNotFound(Runnable call) {
        NotFoundException exception = assertThrows(NotFoundException.class, call::run);
        assertEquals(VehicleReportErrorCodes.VEHICLE_REPORT_NOT_FOUND, exception.getCode());
        return exception;
    }

    // ---------- Access ----------

    @Test
    void aVisitorReadsTheReportOfAPublishedListingWithoutPlateVinNorAnnotationTexts() {
        UUID id = givenPublishedListing(registryReport("REGISTRY_VERIFIED",
                List.of(new Encumbrance("PLEDGE", "2500000 a favor de BANCO X, deudor JUAN PEREZ", true)),
                List.of(new Extra("TRANSFER_COUNT", "3", "CREDID", CHECKED),
                        new Extra("ANNOTATIONS", "Anotación a nombre de MARIA ROJAS", "CREDID", CHECKED))));
        givenDecodedVin(List.of(recall()), "NHTSA");

        VehicleReportViews.Report report = service.forListing(id);

        assertEquals("LISTING", report.context());
        assertEquals("PUBLIC", report.audience());
        assertNull(report.vehicle().plate());
        assertEquals(7, report.vehicle().plateLastDigit());
        assertNull(report.vehicle().vin());
        assertEquals("1HG**************", report.vehicle().vinMasked());
        assertEquals("Hyundai", report.vehicle().brand());

        VehicleReportViews.RegistrySection registrySection = report.registry();
        assertEquals(SectionStatus.DISPONIBLE, registrySection.meta().status());
        assertEquals("REGISTRO_NACIONAL_CREDID", registrySection.meta().source());
        assertEquals(CHECKED, registrySection.meta().checkedAt());
        assertTrue(registrySection.transferBlocked());
        // Only public attributes: never the VIN nor the engine number.
        assertEquals(List.of("BRAND", "MODEL", "YEAR"),
                registrySection.attributes().stream().map(VehicleReportViews.Attribute::key).toList());
        assertEquals("PLEDGE", registrySection.encumbrances().get(0).type());
        assertNull(registrySection.encumbrances().get(0).description());
        assertEquals("3", registrySection.transferCount().value());
        assertEquals(SectionStatus.DISPONIBLE, registrySection.annotations().status());
        assertNull(registrySection.annotations().value());
        assertTrue(registrySection.annotations().restricted());

        // No personal text anywhere in what the visitor gets.
        String json = json(report);
        assertFalse(json.contains("PEREZ"));
        assertFalse(json.contains("ROJAS"));
        assertFalse(json.contains(VIN));
        assertFalse(json.contains("BCD123"));
        assertFalse(json.contains("G4NA123456"));
        assertFalse(json.contains(seller.toString()));
    }

    @Test
    void aListingThatIsNotPublishedDoesNotExistForOthers() {
        UUID id = UUID.randomUUID();
        when(listings.findListing(id)).thenReturn(Optional.of(listing(id, seller, "DRAFT", null, 90000, "1")));
        assertNotFound(() -> service.forListing(id));
        when(currentUser.optionalId()).thenReturn(Optional.of(stranger));
        assertNotFound(() -> service.forListing(id));
        assertNotFound(() -> service.healthyMileageForListing(id));
        when(listings.findListing(id)).thenReturn(Optional.of(listing(id, seller, "SOLD", "2025-01-01", 1, "1")));
        assertNotFound(() -> service.forListing(id));
        UUID unknown = UUID.randomUUID();
        when(listings.findListing(unknown)).thenReturn(Optional.empty());
        assertNotFound(() -> service.forListing(unknown));
        verify(registryReports, never()).find(any());
        verify(vinInsights, never()).insight(any());
    }

    @Test
    void theSellerOfADraftOnlySeesRegistryDataThatIsTheirs() {
        UUID id = UUID.randomUUID();
        ListingRecord draft = listing(id, seller, "DRAFT", null, 90000, "11000000");
        when(listings.findListing(id)).thenReturn(Optional.of(draft));
        when(listings.listByVehicle(vehicleId)).thenReturn(List.of(draft));
        when(registryReports.find(vehicleId)).thenReturn(Optional.of(registryReport("REGISTRY_VERIFIED",
                List.of(new Encumbrance("ANNOTATION", "texto del registro", false)), List.of())));
        when(currentUser.optionalId()).thenReturn(Optional.of(seller));

        when(registry.ownsRegistryData(vehicleId, seller)).thenReturn(false);
        VehicleReportViews.Report hidden = service.forListing(id);
        assertEquals("OWNER", hidden.audience());
        assertEquals(SectionStatus.NO_CONSULTADO, hidden.registry().meta().status());
        assertEquals("REGISTRY_NOT_YOURS", hidden.registry().meta().reason());
        assertTrue(hidden.registry().attributes().isEmpty());
        assertEquals("VIN_REQUIRES_REGISTRY", hidden.vin().meta().reason());
        assertNull(hidden.vehicle().vinMasked());

        when(registry.ownsRegistryData(vehicleId, seller)).thenReturn(true);
        VehicleReportViews.Report shown = service.forListing(id);
        assertEquals(SectionStatus.DISPONIBLE, shown.registry().meta().status());
        assertEquals("texto del registro", shown.registry().encumbrances().get(0).description());
        // The seller knows the plate; the complete VIN stays in the backoffice.
        assertEquals("BCD123", shown.vehicle().plate());
        assertNull(shown.vehicle().vin());
    }

    @Test
    void theBackofficeSeesTheCompleteVinAndTheTexts() {
        UUID id = givenPublishedListing(registryReport("REGISTRY_VERIFIED",
                List.of(new Encumbrance("ANNOTATION", "texto completo", false)), List.of()));
        when(currentUser.isBackoffice()).thenReturn(true);
        VehicleReportViews.Report report = service.forListing(id);
        assertEquals("STAFF", report.audience());
        assertEquals(VIN, report.vehicle().vin());
        assertEquals("BCD123", report.vehicle().plate());
        assertEquals("texto completo", report.registry().encumbrances().get(0).description());

        when(registryReports.find(vehicleId)).thenReturn(Optional.of(registryReport("REGISTRY_VERIFIED", List.of(),
                List.of())));
        when(listings.listByVehicle(vehicleId)).thenReturn(List.of());
        assertEquals("BACKOFFICE", service.forVehicle(vehicleId).context());
        UUID unknown = UUID.randomUUID();
        when(registryReports.find(unknown)).thenReturn(Optional.empty());
        assertNotFound(() -> service.forVehicle(unknown));
    }

    @Test
    void aVerificationReportOnlyExistsForWhoOrderedIt() {
        UUID order = UUID.randomUUID();
        when(currentUser.id()).thenReturn(stranger);
        when(verifications.findDelivered(order, stranger)).thenReturn(Optional.empty());
        assertNotFound(() -> service.forVerification(order));
        verify(registryReports, never()).find(any());

        UUID requester = UUID.randomUUID();
        when(currentUser.id()).thenReturn(requester);
        when(verifications.findDelivered(order, requester)).thenReturn(Optional.of(
                new VerificationReportPort.DeliveredReport(order, "VER-1", "BCD-123", null, vehicleId, null,
                        CHECKED)));
        when(registryReports.find(vehicleId)).thenReturn(Optional.of(registryReport("REGISTRY_VERIFIED",
                List.of(new Encumbrance("PLEDGE", "texto con nombres", true)), List.of())));
        UUID publishedId = UUID.randomUUID();
        when(listings.listByVehicle(vehicleId)).thenReturn(List.of(published(publishedId),
                listing(UUID.randomUUID(), seller, "DRAFT", null, 1, "1"),
                listing(UUID.randomUUID(), seller, "REJECTED", "2025-01-01", 2, "1")));

        VehicleReportViews.Report report = service.forVerification(order);
        assertEquals("VERIFICATION", report.context());
        assertEquals("OWNER", report.audience());
        assertEquals("BCD-123", report.vehicle().plate());
        assertEquals(SectionStatus.DISPONIBLE, report.registry().meta().status());
        // Like the delivered report: public attributes only, no annotation texts, no VIN.
        assertNull(report.registry().encumbrances().get(0).description());
        assertNull(report.vehicle().vin());
        // Drafts and rejected listings never appear in the history.
        assertEquals(1, report.history().listings().size());
        assertEquals(publishedId, report.listingId());
        assertFalse(report.history().listings().get(0).current());
    }

    @Test
    void aVerificationWithoutVehicleLeavesTheRegistryAsNotChecked() {
        UUID order = UUID.randomUUID();
        UUID requester = UUID.randomUUID();
        when(currentUser.id()).thenReturn(requester);
        when(verifications.findDelivered(order, requester)).thenReturn(Optional.of(
                new VerificationReportPort.DeliveredReport(order, "VER-2", "XYZ987", null, null, null, CHECKED)));
        VehicleReportViews.Report report = service.forVerification(order);
        assertEquals(SectionStatus.NO_CONSULTADO, report.registry().meta().status());
        assertEquals("REGISTRY_NOT_IN_ORDER", report.registry().meta().reason());
        assertEquals(SectionStatus.SIN_DATOS, report.history().meta().status());
        assertEquals(SectionStatus.NO_CONSULTADO, report.registry().transferCount().status());
        assertNull(report.listingId());
    }

    @Test
    void aGarageCarOfAnotherPersonIsNotFound() {
        UUID owner = UUID.randomUUID();
        UUID car = UUID.randomUUID();
        when(currentUser.id()).thenReturn(owner);
        when(garage.carsOf(owner)).thenReturn(List.of(new GarageVehiclesPort.GarageVehicle(UUID.randomUUID(), "Otro",
                null, null, "Toyota", "Yaris", 2018, "AAA111", null)));
        assertNotFound(() -> service.forGarageCar(car));
        verify(registryReports, never()).findVehicleId(any(), any());
    }

    @Test
    void registeringAPlateInTheGarageDoesNotGiveItsRegistryDataNorOtherSellersListings() {
        UUID owner = UUID.randomUUID();
        UUID car = UUID.randomUUID();
        when(currentUser.id()).thenReturn(owner);
        when(garage.carsOf(owner)).thenReturn(List.of(new GarageVehiclesPort.GarageVehicle(car, "Tucson", null, null,
                "Hyundai", "Tucson", 2019, "BCD123", null)));
        when(registryReports.findVehicleId("CR", "BCD123")).thenReturn(Optional.of(vehicleId));
        when(registry.ownsRegistryData(vehicleId, owner)).thenReturn(false);
        when(verifications.listDeliveredByPlate(owner, "BCD123")).thenReturn(List.of());
        UUID inspection = UUID.randomUUID();
        when(listings.listByVehicle(vehicleId)).thenReturn(List.of(published(UUID.randomUUID())));
        when(inspections.measuredOdometer(vehicleId)).thenReturn(List.of(
                new OdometerPoint(inspection, 150000, "ANALYST", CHECKED)));

        VehicleReportViews.Report report = service.forGarageCar(car);

        assertEquals("GARAGE", report.context());
        assertEquals("BCD123", report.vehicle().plate());
        assertEquals("Hyundai", report.vehicle().brand());
        assertEquals(SectionStatus.NO_CONSULTADO, report.registry().meta().status());
        assertEquals("REGISTRY_REQUIRES_VERIFICATION", report.registry().meta().reason());
        assertEquals(SectionStatus.NO_CONSULTADO, report.vin().meta().status());
        // Another seller's listing of that plate and its inspections stay out.
        assertTrue(report.history().listings().isEmpty());
        assertTrue(report.history().mileage().isEmpty());
        assertNull(report.listingId());
        verify(registryReports, never()).find(any());
        verify(vinInsights, never()).insight(VIN);
    }

    @Test
    void aGarageOwnerWithADeliveredVerificationOfThatPlateGetsTheRegistry() {
        UUID owner = UUID.randomUUID();
        UUID car = UUID.randomUUID();
        when(currentUser.id()).thenReturn(owner);
        when(garage.carsOf(owner)).thenReturn(List.of(new GarageVehiclesPort.GarageVehicle(car, "Tucson", null, null,
                null, null, null, "BCD123", null)));
        when(registryReports.findVehicleId("CR", "BCD123")).thenReturn(Optional.of(vehicleId));
        when(verifications.listDeliveredByPlate(owner, "BCD123")).thenReturn(List.of(
                new VerificationReportPort.DeliveredReport(UUID.randomUUID(), "VER-9", "BCD123", null, vehicleId,
                        null, CHECKED)));
        when(registryReports.find(vehicleId)).thenReturn(Optional.of(registryReport("REGISTRY_VERIFIED",
                List.of(new Encumbrance("ANNOTATION", "texto", false)), List.of())));
        when(listings.listByVehicle(vehicleId)).thenReturn(List.of(published(UUID.randomUUID())));

        VehicleReportViews.Report report = service.forGarageCar(car);
        assertEquals(SectionStatus.DISPONIBLE, report.registry().meta().status());
        // Not their own registry lookup: the texts stay hidden, as in the verification report.
        assertNull(report.registry().encumbrances().get(0).description());
        assertEquals(1, report.history().listings().size());
        // Brand and year come from the listing when the owner did not type them.
        assertEquals(2019, report.vehicle().modelYear());
    }

    // ---------- Sections ----------

    @Test
    void registryDataThatIsNotVerifiedIsNotShown() {
        UUID id = givenPublishedListing(registryReport("REGISTRY_IN_REVIEW", List.of(), List.of()));
        VehicleReportViews.Report report = service.forListing(id);
        assertEquals(SectionStatus.NO_CONSULTADO, report.registry().meta().status());
        assertEquals("REGISTRY_IN_REVIEW", report.registry().meta().reason());
        assertNull(report.registry().meta().checkedAt());
        assertTrue(report.registry().attributes().isEmpty());
        // Without verified registry data the VIN is not decoded either.
        assertEquals("VIN_REQUIRES_REGISTRY", report.vin().meta().reason());
        verify(vinInsights, never()).insight(VIN);
    }

    @Test
    void theOptionalRegistryDataIsSinDatosUntilCredidDeliversIt() {
        UUID id = givenPublishedListing(registryReport("REGISTRY_VERIFIED", List.of(), List.of()));
        VehicleReportViews.RegistrySection registrySection = service.forListing(id).registry();
        assertEquals(SectionStatus.DISPONIBLE, registrySection.meta().status());
        for (VehicleReportViews.Datum datum : List.of(registrySection.transferCount(),
                registrySection.registrationDate(), registrySection.collisionAnnotation(),
                registrySection.annotations())) {
            assertEquals(SectionStatus.SIN_DATOS, datum.status());
            assertNull(datum.value());
            assertFalse(datum.collisionMention());
        }
    }

    @Test
    void annotationsAreOnlyMarkedAsCollisionWithConfiguredKeywords() {
        List<Encumbrance> encumbrances = List.of(
                new Encumbrance("ANNOTATION", "Anotación por COLISIÓN en vía pública", false),
                new Encumbrance("PLEDGE", "1500000", true));
        UUID id = givenPublishedListing(registryReport("REGISTRY_VERIFIED", encumbrances,
                List.of(new Extra("COLLISION_ANNOTATION", "Parte de tránsito 2021", "CREDID", CHECKED))));
        when(currentUser.isBackoffice()).thenReturn(true);

        // Empty by default: shown as they are, nothing is classified.
        VehicleReportViews.RegistrySection plain = service.forListing(id).registry();
        assertEquals("Anotación por COLISIÓN en vía pública", plain.encumbrances().get(0).description());
        assertFalse(plain.encumbrances().get(0).collisionMention());
        assertFalse(plain.collisionAnnotation().collisionMention());
        assertEquals("ANNOTATION", plain.encumbrances().get(0).type());

        service.settings.collisionKeywords = Optional.of(List.of("colision", " Parte de Tránsito "));
        VehicleReportViews.RegistrySection marked = service.forListing(id).registry();
        assertTrue(marked.encumbrances().get(0).collisionMention());
        assertFalse(marked.encumbrances().get(1).collisionMention());
        assertTrue(marked.collisionAnnotation().collisionMention());
        assertEquals("Parte de tránsito 2021", marked.collisionAnnotation().value());
    }

    @Test
    void recallsComeFromTheDecodedVinWithTheirSourceAndDate() {
        UUID id = givenPublishedListing(registryReport("REGISTRY_VERIFIED", List.of(), List.of()));
        givenDecodedVin(List.of(recall()), "NHTSA");
        VehicleReportViews.Report report = service.forListing(id);
        assertEquals(SectionStatus.DISPONIBLE, report.vin().meta().status());
        assertEquals("NHTSA", report.vin().meta().source());
        assertEquals(CHECKED, report.vin().meta().checkedAt());
        assertEquals("VALID", report.vin().validity());
        assertEquals("Accord", report.vin().decoded().model());
        assertEquals(SectionStatus.DISPONIBLE, report.recalls().meta().status());
        assertEquals("HONDA", report.recalls().make());
        assertEquals("19V182000", report.recalls().items().get(0).campaignNumber());

        // The source answered without campaigns: «sin datos», never «sin retiros» nor «sin problemas».
        givenDecodedVin(List.of(), "DEMO");
        VehicleReportViews.Report empty = service.forListing(id);
        assertEquals(SectionStatus.SIN_DATOS, empty.recalls().meta().status());
        assertEquals("NO_RECALLS_LISTED", empty.recalls().meta().reason());
        assertEquals("DEMO", empty.recalls().meta().source());
    }

    @Test
    void aVinOfAnotherMarketIsSinDatosAndADisabledProviderIsNoConsultado() {
        UUID id = givenPublishedListing(registryReport("REGISTRY_VERIFIED", List.of(), List.of()));
        when(vinInsights.insight(VIN)).thenReturn(new VinInsight(State.CHECK_DIGIT_MISMATCH, VIN, null, null, null,
                null, List.of()));
        VehicleReportViews.Report other = service.forListing(id);
        assertEquals(SectionStatus.SIN_DATOS, other.vin().meta().status());
        assertEquals("VIN_NOT_US_MARKET", other.vin().meta().reason());
        assertEquals("CHECK_DIGIT_MISMATCH", other.vin().validity());
        assertEquals(SectionStatus.SIN_DATOS, other.recalls().meta().status());

        when(vinInsights.insight(VIN)).thenReturn(new VinInsight(State.DISABLED, VIN, null, null, null, null,
                List.of()));
        VehicleReportViews.Report disabled = service.forListing(id);
        assertEquals(SectionStatus.NO_CONSULTADO, disabled.vin().meta().status());
        assertEquals("PROVIDER_DISABLED", disabled.vin().meta().reason());
        assertEquals(SectionStatus.NO_CONSULTADO, disabled.recalls().meta().status());

        when(vinInsights.insight(VIN)).thenThrow(new IllegalStateException("boom"));
        assertEquals("PROVIDER_UNAVAILABLE", service.forListing(id).vin().meta().reason());
    }

    @Test
    void sourcesThatDoNotExistAreAlwaysNoConsultado() {
        UUID id = givenPublishedListing(registryReport("REGISTRY_VERIFIED", List.of(), List.of()));
        VehicleReportViews.Report report = service.forListing(id);
        // No free service for the title history in the United States and no provider contracted.
        assertEquals(SectionStatus.NO_CONSULTADO, report.usHistory().meta().status());
        assertEquals("PROVIDER_NOT_CONTRACTED", report.usHistory().meta().reason());
        assertTrue(report.usHistory().brands().isEmpty());
        // COSEVI has no service Motoria can query.
        assertEquals(SectionStatus.NO_CONSULTADO, report.road().fines().status());
        assertEquals("COSEVI", report.road().fines().source());
        assertEquals("NO_PUBLIC_SERVICE", report.road().fines().reason());
    }

    @Test
    void marchamoAndRtvAreWhatTheSellerDeclaredPlusTheConfirmedTiveCard() {
        UUID id = givenPublishedListing(registryReport("REGISTRY_VERIFIED", List.of(), List.of()));
        VehicleReportViews.RoadSection declared = service.forListing(id).road();
        assertEquals(Boolean.TRUE, declared.marchamoPaid());
        assertNull(declared.rtvCurrent());
        assertEquals("SELLER_DECLARED", declared.declarations().source());
        assertNull(declared.technicalReview());

        LocalDate nextYear = LocalDate.now().plusYears(1);
        when(inspections.latestTechnicalReview(any(), anyList())).thenReturn(Optional.of(
                new VehicleInspectionHistoryPort.TechnicalReview(LocalDate.now().minusMonths(2), nextYear,
                        "FAVORABLE_MINOR", 97000, CHECKED)));
        VehicleReportViews.RoadSection verified = service.forListing(id).road();
        assertTrue(verified.technicalReview().current());
        assertEquals("MOTORIA", verified.declarations().source());

        when(inspections.latestTechnicalReview(any(), anyList())).thenReturn(Optional.of(
                new VehicleInspectionHistoryPort.TechnicalReview(LocalDate.now().minusMonths(2), nextYear,
                        "UNFAVORABLE", 97000, CHECKED)));
        assertFalse(service.forListing(id).road().technicalReview().current());
    }

    // ---------- Declared mileage against the card of the technical review ----------

    private void givenConfirmedCard(int odometerKm, Integer previousKm) {
        when(inspections.latestTechnicalReview(any(), anyList())).thenReturn(Optional.of(
                new VehicleInspectionHistoryPort.TechnicalReview(LocalDate.now().minusMonths(6),
                        LocalDate.now().plusMonths(6), "FAVORABLE", odometerKm, previousKm, CHECKED)));
    }

    @Test
    void withoutACardTheComparisonHasNoDataAndNothingAsksToVerify() {
        UUID id = givenPublishedListing(null);

        VehicleReportViews.HealthyMileageView healthy = service.forListing(id).healthyMileage();

        assertEquals("NO_CARD", healthy.review().status());
        assertEquals(SectionStatus.SIN_DATOS, healthy.review().meta().status());
        assertEquals("TARJETA_REVISION_TECNICA", healthy.review().meta().source());
        assertEquals("NO_REVIEW_CARD", healthy.review().meta().reason());
        assertNull(healthy.verify());
        assertNotNull(healthy.classification());
    }

    @Test
    void aDeclaredMileageCoherentWithTheConfirmedCardIsConsistent() {
        UUID id = givenPublishedListing(null);
        givenConfirmedCard(90000, 78000);

        VehicleReportViews.HealthyMileageView healthy = service.healthyMileageForListing(id);

        VehicleReportViews.ReviewMileage review = healthy.review();
        assertEquals("CONSISTENT", review.status());
        assertTrue(review.confirmed());
        assertNull(review.readingSource());
        assertEquals(90000, review.reviewKm());
        assertEquals(78000, review.previousKm());
        assertEquals(96000, review.declaredKm());
        assertEquals(6000, review.differenceKm());
        assertEquals(1000, review.toleranceKm());
        assertEquals(40000, review.maxKmPerYear());
        assertFalse(review.previousHigher());
        assertNull(healthy.verify());
    }

    @Test
    void aDeclaredMileageBelowTheConfirmedCardAsksToVerifyTheMileage() {
        UUID id = givenPublishedListing(null);
        givenConfirmedCard(131000, 118000);

        VehicleReportViews.Report report = service.forListing(id);

        VehicleReportViews.ReviewMileage review = report.healthyMileage().review();
        assertEquals("DECLARED_BELOW_REVIEW", review.status());
        assertEquals(-35000, review.differenceKm());
        assertEquals("REVIEW_DECLARED_BELOW", report.healthyMileage().verify());
        assertEquals("REVIEW_DECLARED_BELOW", service.healthyMileageForListing(id).verify());
        // The card is a reading of the trajectory, with its source.
        assertTrue(report.history().mileage().stream()
                .anyMatch(point -> "TECHNICAL_REVIEW".equals(point.source()) && point.km() == 131000));
    }

    @Test
    void aDeclaredMileageFarAboveTheCardIsOnlyASoftNotice() {
        UUID id = givenPublishedListing(null);
        givenConfirmedCard(40000, null);

        VehicleReportViews.HealthyMileageView healthy = service.healthyMileageForListing(id);

        assertEquals("UNUSUAL_INCREASE", healthy.review().status());
        assertEquals(56000, healthy.review().differenceKm());
        assertNull(healthy.verify());
    }

    @Test
    void aCardWhoseCurrentOdometerIsBelowItsPreviousOneAsksToVerify() {
        UUID id = givenPublishedListing(null);
        givenConfirmedCard(95500, 140000);

        VehicleReportViews.HealthyMileageView healthy = service.healthyMileageForListing(id);

        assertEquals("CONSISTENT", healthy.review().status());
        assertTrue(healthy.review().previousHigher());
        assertEquals("REVIEW_ODOMETER_ORDER", healthy.verify());
    }

    @Test
    void aCardThatWasOnlyReadIsShownToTheSellerAsUnconfirmedAndNeverToTheVisitor() {
        UUID id = givenPublishedListing(null);
        when(inspections.pendingTechnicalReview(id)).thenReturn(Optional.of(
                new VehicleInspectionHistoryPort.UnconfirmedReview(LocalDate.now().minusMonths(3), 131000, null, "AI",
                        CHECKED)));

        VehicleReportViews.HealthyMileageView visitor = service.healthyMileageForListing(id);
        assertEquals("NO_CARD", visitor.review().status());
        verify(inspections, never()).pendingTechnicalReview(any());

        when(currentUser.optionalId()).thenReturn(Optional.of(seller));
        VehicleReportViews.Report own = service.forListing(id);
        VehicleReportViews.ReviewMileage review = own.healthyMileage().review();
        assertEquals("DECLARED_BELOW_REVIEW", review.status());
        assertFalse(review.confirmed());
        assertEquals("AI", review.readingSource());
        // Not a fact yet: it neither asks to verify nor joins the trajectory.
        assertNull(own.healthyMileage().verify());
        assertTrue(own.history().mileage().stream().noneMatch(point -> "TECHNICAL_REVIEW".equals(point.source())));

        // The confirmed card wins over a newer one that still waits.
        givenConfirmedCard(96500, null);
        assertTrue(service.forListing(id).healthyMileage().review().confirmed());
    }

    @Test
    void aLaterListingWithLessMileageIsAMileageInconsistency() {
        UUID oldId = UUID.randomUUID();
        UUID newId = UUID.randomUUID();
        ListingRecord sold = listing(oldId, UUID.randomUUID(), "SOLD", "2024-02-01", 148000, "12500000");
        ListingRecord current = published(newId);
        when(listings.findListing(newId)).thenReturn(Optional.of(current));
        when(listings.listByVehicle(vehicleId)).thenReturn(List.of(current, sold));
        when(registryReports.find(vehicleId)).thenReturn(Optional.empty());
        UUID inspection = UUID.randomUUID();
        when(inspections.completedByVehicle(vehicleId)).thenReturn(List.of(
                new InspectionRecord(inspection, oldId, "PARTNER", "PARTNER_INSPECTED",
                        Instant.parse("2024-02-10T12:00:00Z"), 1, 2, 3, List.of("BRAKES")),
                new InspectionRecord(UUID.randomUUID(), newId, "AI_ONLY", "NOT_CERTIFIED",
                        Instant.parse("2026-11-05T12:00:00Z"), 0, 1, 0, List.of())));
        when(inspections.measuredOdometer(vehicleId)).thenReturn(List.of(
                new OdometerPoint(inspection, 148300, "ANALYST", Instant.parse("2024-02-10T12:00:00Z"))));

        VehicleReportViews.HistorySection history = service.forListing(newId).history();

        assertEquals(SectionStatus.DISPONIBLE, history.meta().status());
        assertEquals(2, history.listings().size());
        assertEquals("SOLD", history.listings().get(0).status());
        assertFalse(history.listings().get(0).current());
        assertTrue(history.listings().get(1).current());
        assertEquals(List.of(148000, 148300, 96000),
                history.mileage().stream().map(VehicleReportViews.MileagePoint::km).toList());
        assertEquals(1, history.mileageInconsistencies().size());
        VehicleReportViews.MileageInconsistency inconsistency = history.mileageInconsistencies().get(0);
        assertEquals(148300, inconsistency.earlier().km());
        assertEquals("INSPECTION_MEASURED", inconsistency.earlier().source());
        assertEquals(96000, inconsistency.later().km());
        assertEquals(52300, inconsistency.dropKm());
        // The chip of the listing says «por verificar» also for an inconsistency of the history in Motoria.
        assertEquals("HISTORY_INCONSISTENCY", service.healthyMileageForListing(newId).verify());
        // A visitor only reads the inspection that ended in a certificate.
        assertEquals(1, history.inspections().size());
        assertEquals("PARTNER_INSPECTED", history.inspections().get(0).level());
        assertEquals(List.of("BRAKES"), history.inspections().get(0).categories());

        when(currentUser.isBackoffice()).thenReturn(true);
        assertEquals(2, service.forListing(newId).history().inspections().size());
    }

    @Test
    void theHealthyMileageUsesTheLatestMileageAndSaysWhatItComparedWith() {
        UUID id = givenPublishedListing(null);
        VehicleReportViews.HealthyMileageView healthy = service.forListing(id).healthyMileage();
        assertEquals(96000, healthy.km());
        assertEquals("LISTING_DECLARED", healthy.kmSource());
        assertEquals("CONFIGURED_AVERAGE", healthy.basis());
        assertEquals(0, healthy.sampleSize());
        assertEquals(2019, healthy.modelYear());
        assertNotNull(healthy.classification());
        assertFalse(healthy.band().isEmpty());
        assertEquals(healthy.classification(), service.healthyMileageForListing(id).classification());
    }

    @Test
    void theCostOnlyShowsWhatHasASourceAndNamesWhatDoesNot() {
        UUID id = givenPublishedListing(null);
        VehicleReportViews.CostSection none = service.forListing(id).cost();
        assertEquals(SectionStatus.SIN_DATOS, none.meta().status());
        assertNull(none.fairPrice());
        assertNull(none.runningCost());
        assertEquals(List.of("MARCHAMO_AMOUNT", "FUEL_PRICE", "INSURANCE", "RTV_FEE"), none.withoutSource());

        when(pricing.fairPrice(id)).thenReturn(Optional.of(new VehiclePricingPort.FairPrice("ESTIMATED", "CRC",
                new BigDecimal("11500000"), new BigDecimal("10800000"), new BigDecimal("11600000"),
                new BigDecimal("12400000"), "WITHIN", "MEDIUM", 12, "fair-price-v1", CHECKED)));
        when(pricing.runningCost("CR", "Hyundai", "Tucson", 2019)).thenReturn(Optional.of(
                new VehiclePricingPort.RunningCost(new BigDecimal("12.5"), null, null, "Ficha del fabricante",
                        LocalDate.of(2026, 1, 15))));
        VehicleReportViews.CostSection cost = service.forListing(id).cost();
        assertEquals(SectionStatus.DISPONIBLE, cost.meta().status());
        assertEquals("WITHIN", cost.fairPrice().position());
        assertEquals(12, cost.fairPrice().comparables());
        assertEquals(new BigDecimal("12.5"), cost.runningCost().kmPerLiter());
        assertEquals("Ficha del fabricante", cost.runningCost().sourceName());
    }

    @Test
    void theReportNeverStatesThatAVehicleHadNoAccidents() {
        UUID id = givenPublishedListing(registryReport("REGISTRY_VERIFIED", List.of(), List.of()));
        givenDecodedVin(List.of(), "NHTSA");
        String json = json(service.forListing(id)).toLowerCase(Locale.ROOT);
        for (String forbidden : List.of("sin accidentes", "libre de choques", "no accidents", "accident free",
                "clean title", "no_accident", "accident_free")) {
            assertFalse(json.contains(forbidden), forbidden);
        }
    }

    private static String json(Object value) {
        try {
            return new ObjectMapper().findAndRegisterModules().writeValueAsString(value);
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }
}
