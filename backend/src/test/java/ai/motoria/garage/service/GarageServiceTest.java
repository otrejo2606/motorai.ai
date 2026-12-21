package ai.motoria.garage.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.CatalogEntry;
import ai.motoria.common.port.CatalogPort;
import ai.motoria.common.port.InspectionHistoryPort;
import ai.motoria.common.port.VehicleAttributeSnapshot;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.common.port.VerificationReportPort;
import ai.motoria.garage.domain.GarageCar;
import ai.motoria.garage.domain.GarageReport;
import ai.motoria.garage.domain.GarageReportKind;
import ai.motoria.garage.domain.GarageReportSource;
import ai.motoria.garage.domain.InsuranceStatus;
import ai.motoria.garage.domain.ReminderConsent;
import ai.motoria.garage.dto.GarageRequests;
import ai.motoria.garage.dto.GarageViews;
import ai.motoria.garage.exception.GarageErrorCodes;
import ai.motoria.garage.repository.GarageCarRepository;
import ai.motoria.garage.repository.GarageReminderRepository;
import ai.motoria.garage.repository.GarageReportRepository;
import ai.motoria.garage.repository.ReminderConsentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-mi-garaje: register without publishing, catalog names, one car per plate, reports linked for the plate and the
 * owner, declared insurance, the permission for reminders and deleting the garage.
 */
class GarageServiceTest {

    private final GarageCarRepository cars = mock(GarageCarRepository.class);
    private final GarageReportRepository reports = mock(GarageReportRepository.class);
    private final GarageReminderRepository reminders = mock(GarageReminderRepository.class);
    private final ReminderConsentRepository consents = mock(ReminderConsentRepository.class);
    private final CatalogPort catalog = mock(CatalogPort.class);
    private final VerificationReportPort verifications = mock(VerificationReportPort.class);
    private final InspectionHistoryPort inspections = mock(InspectionHistoryPort.class);
    private final VehicleRegistryPort registry = mock(VehicleRegistryPort.class);
    private final UUID owner = UUID.randomUUID();
    private final List<GarageReport> persistedReports = new ArrayList<>();
    private GarageService service;

    @BeforeEach
    void setUp() {
        service = new GarageService();
        service.cars = cars;
        service.reports = reports;
        service.reminders = reminders;
        service.consents = consents;
        service.catalogPort = catalog;
        service.verificationReportPort = verifications;
        service.vehicleRegistryPort = registry;
        service.settings = GarageTestSupport.settings();
        GarageReportLinker linker = new GarageReportLinker();
        linker.verificationReportPort = verifications;
        linker.inspectionHistoryPort = inspections;
        linker.reports = reports;
        service.linker = linker;
        when(cars.findByOwnerAndPlateKey(any(), any())).thenReturn(Optional.empty());
        when(reports.listByCars(anyList())).thenReturn(List.of());
        when(reports.findLinked(any(), any(), any())).thenReturn(Optional.empty());
        when(reminders.findSent(any(), any(), any())).thenReturn(Optional.empty());
        when(consents.findByIdOptional(any())).thenReturn(Optional.empty());
        when(verifications.listDeliveredByPlate(any(), any())).thenReturn(List.of());
        when(inspections.completedOfSeller(any(), any())).thenReturn(List.of());
        org.mockito.Mockito.doAnswer(invocation -> persistedReports.add(invocation.getArgument(0)))
                .when(reports).persist(any(GarageReport.class));
    }

    private static GarageRequests.SaveCar typed(String plate) {
        return new GarageRequests.SaveCar(plate, null, null, "Toyota", "Corolla", 2019, "El blanco", 85000);
    }

    private GarageCar owned(String plate) {
        GarageCar car = GarageCar.register(owner, "CR", plate);
        car.describe(null, null, "Toyota", "Corolla", 2019, null, null, 2027);
        when(cars.findByIdOptional(car.getId())).thenReturn(Optional.of(car));
        return car;
    }

    @Test
    void registersACarWithoutPublishingItAndLinksTheReportsOfThePlate() {
        UUID order = UUID.randomUUID();
        UUID inspection = UUID.randomUUID();
        when(verifications.listDeliveredByPlate(owner, "BCD123")).thenReturn(List.of(new VerificationReportPort
                .DeliveredReport(order, "VER-ABCDE", "BCD-123", null, null, null, Instant.parse("2026-11-02T15:00:00Z"))));
        when(inspections.completedOfSeller(owner, "BCD123")).thenReturn(List.of(new InspectionHistoryPort
                .CompletedInspection(inspection, UUID.randomUUID(), "AI_INSPECTED", Instant.parse("2026-10-01T15:00:00Z"))));

        GarageViews.Car car = service.create(owner, typed(" bcd-123 "));

        verify(cars).persist(any(GarageCar.class));
        assertEquals("BCD-123", car.plate());
        assertEquals("Toyota", car.brand());
        assertEquals("El blanco", car.nickname());
        assertNull(car.insurance());
        assertEquals(2, car.reports().size());
        assertEquals(GarageReportKind.VERIFICATION, car.reports().get(0).kind());
        assertEquals("VER-ABCDE", car.reports().get(0).code());
        assertEquals("/mis-verificaciones/" + order + "/informe", car.reports().get(0).link());
        assertEquals(GarageReportSource.AUTO, car.reports().get(0).savedBy());
        assertEquals("/inspections/" + inspection + "/report", car.reports().get(1).link());
        assertEquals("AI_INSPECTED", car.reports().get(1).level());
    }

    @Test
    void makeAndModelComeWithTheNamesOfTheCatalog() {
        when(catalog.describe(List.of("TOYOTA", "TOYOTA.COROLLA"))).thenReturn(List.of(
                CatalogEntry.of("TOYOTA", "Toyota", null), CatalogEntry.of("TOYOTA.COROLLA", "Corolla", "TOYOTA")));
        GarageViews.Car car = service.create(owner, new GarageRequests.SaveCar("BCD123", "TOYOTA", "TOYOTA.COROLLA",
                "texto viejo", "otro", 2019, null, null));
        verify(catalog).checkSelection("TOYOTA", "TOYOTA.COROLLA", null, null);
        assertEquals("Toyota", car.brand());
        assertEquals("Corolla", car.model());
        assertEquals("TOYOTA.COROLLA", car.modelCode());
    }

    @Test
    void rejectsAnInvalidPlateMissingDataARepeatedPlateAndTooManyCars() {
        assertEquals(GarageErrorCodes.GARAGE_INVALID_PLATE, assertThrows(InvalidRequestException.class,
                () -> service.create(owner, typed("ab"))).getCode());
        assertEquals(GarageErrorCodes.GARAGE_INVALID_DATA, assertThrows(InvalidRequestException.class,
                () -> service.create(owner, new GarageRequests.SaveCar("BCD123", null, null, "Toyota", null, 2019,
                        null, null))).getCode());
        GarageCar existing = owned("BCD123");
        when(cars.findByOwnerAndPlateKey(owner, "BCD123")).thenReturn(Optional.of(existing));
        assertEquals(GarageErrorCodes.GARAGE_DUPLICATE_PLATE, assertThrows(BusinessRuleException.class,
                () -> service.create(owner, typed("bcd 123"))).getCode());
        when(cars.countByOwner(owner)).thenReturn(3L);
        assertEquals(GarageErrorCodes.GARAGE_TOO_MANY_CARS, assertThrows(BusinessRuleException.class,
                () -> service.create(owner, typed("XYZ789"))).getCode());
        verify(cars, never()).persist(any(GarageCar.class));
    }

    @Test
    void anotherPersonsCarIsNotFound() {
        GarageCar car = owned("BCD123");
        UUID stranger = UUID.randomUUID();
        assertEquals(GarageErrorCodes.GARAGE_CAR_NOT_FOUND, assertThrows(NotFoundException.class,
                () -> service.delete(stranger, car.getId())).getCode());
        assertThrows(NotFoundException.class, () -> service.saveInsurance(stranger, car.getId(),
                new GarageRequests.SaveInsurance(LocalDate.now().plusDays(20), null)));
        verify(cars, never()).delete(any(GarageCar.class));
    }

    @Test
    void changingThePlateLinksTheReportsOfTheNewPlate() {
        GarageCar car = owned("BCD123");
        service.update(owner, car.getId(), typed("XYZ789"));
        verify(reports).deleteByCar(car.getId());
        verify(verifications).listDeliveredByPlate(owner, "XYZ789");
        assertEquals("XYZ789", car.getPlate());
    }

    @Test
    void theInsuranceIsDeclaredByTheOwnerAndNeverCurrent() {
        GarageCar car = owned("BCD123");
        LocalDate expires = LocalDate.now(GarageTestSupport.settings().zone()).plusDays(25);
        GarageViews.Car view = service.saveInsurance(owner, car.getId(),
                new GarageRequests.SaveInsurance(expires, "Aseguradora Demo (ficticia)"));
        assertEquals(InsuranceStatus.DECLARED, view.insurance().status());
        assertFalse(view.insurance().current());
        assertEquals(25, view.insurance().daysLeft());
        assertEquals(expires.minusDays(30), view.insurance().reminderOn());
        assertEquals(GarageErrorCodes.GARAGE_INSURANCE_DATE, assertThrows(InvalidRequestException.class,
                () -> service.saveInsurance(owner, car.getId(),
                        new GarageRequests.SaveInsurance(LocalDate.now().plusYears(5), null))).getCode());
        assertNull(service.clearInsurance(owner, car.getId()).insurance());
    }

    @Test
    void thePermissionNeedsTheCurrentTextAndCanBeWithdrawn() {
        assertEquals(GarageErrorCodes.GARAGE_CONSENT_VERSION, assertThrows(InvalidRequestException.class,
                () -> service.changeConsent(owner, new GarageRequests.ReminderConsentChange(true, "2020-01")))
                .getCode());
        ArgumentCaptor<ReminderConsent> saved = ArgumentCaptor.forClass(ReminderConsent.class);
        GarageViews.Consent granted = service.changeConsent(owner,
                new GarageRequests.ReminderConsentChange(true, "2026-12"));
        verify(consents).persist(saved.capture());
        assertTrue(granted.granted());
        assertEquals("2026-12", granted.textVersion());

        when(consents.findByIdOptional(owner)).thenReturn(Optional.of(saved.getValue()));
        GarageViews.Consent withdrawn = service.changeConsent(owner,
                new GarageRequests.ReminderConsentChange(false, null));
        assertFalse(withdrawn.granted());
        assertTrue(withdrawn.withdrawnAt() != null);
    }

    @Test
    void savingADeliveredVerificationRegistersTheCarWithTheRegistryData() {
        UUID order = UUID.randomUUID();
        UUID vehicle = UUID.randomUUID();
        when(verifications.findDelivered(order, owner)).thenReturn(Optional.of(new VerificationReportPort
                .DeliveredReport(order, "VER-ABCDE", "BCD123", null, vehicle, null, Instant.now())));
        when(registry.findVehicle(vehicle)).thenReturn(Optional.of(new VehicleSnapshot(vehicle, "CR", "BCD123",
                VehicleSnapshot.STATUS_VERIFIED, false, null, Instant.now(), List.of(
                new VehicleAttributeSnapshot("BRAND", "HYUNDAI", "REGISTRY", true),
                new VehicleAttributeSnapshot("MODEL", "TUCSON", "REGISTRY", true),
                new VehicleAttributeSnapshot("YEAR", "2021", "REGISTRY", true)))));

        GarageViews.Car car = service.saveVerification(owner, order);

        assertEquals("HYUNDAI", car.brand());
        assertEquals(2021, car.modelYear());
        assertEquals(1, persistedReports.size());
        assertEquals(GarageReportSource.USER, persistedReports.get(0).getSavedBy());
        assertEquals(order, persistedReports.get(0).getSourceId());
    }

    @Test
    void anOrderThatIsNotDeliveredOrNotOwnCannotBeSaved() {
        UUID order = UUID.randomUUID();
        when(verifications.findDelivered(order, owner)).thenReturn(Optional.empty());
        assertEquals(GarageErrorCodes.GARAGE_REPORT_NOT_FOUND, assertThrows(NotFoundException.class,
                () -> service.saveVerification(owner, order)).getCode());
    }

    @Test
    void aRemovedReportIsHiddenAndNotLinkedAgain() {
        GarageCar car = owned("BCD123");
        UUID order = UUID.randomUUID();
        GarageReport row = GarageReport.link(car.getId(), GarageReportKind.VERIFICATION, order, "VER-ABCDE", null,
                Instant.now(), GarageReportSource.AUTO);
        when(reports.findByIdOptional(row.getId())).thenReturn(Optional.of(row));
        when(reports.listByCars(List.of(car.getId()))).thenReturn(List.of(row));
        GarageViews.Car view = service.removeReport(owner, car.getId(), row.getId());
        assertTrue(row.isRemoved());
        assertTrue(view.reports().isEmpty());

        when(cars.listByOwner(owner)).thenReturn(List.of(car));
        when(verifications.listDeliveredByPlate(owner, "BCD123")).thenReturn(List.of(new VerificationReportPort
                .DeliveredReport(order, "VER-ABCDE", "BCD123", null, null, null, Instant.now())));
        GarageViews.Garage garage = service.mine(owner);
        assertTrue(garage.cars().get(0).reports().isEmpty());
        assertTrue(persistedReports.isEmpty());
    }

    @Test
    void deletingTheGarageDeletesCarsReportsRemindersAndThePermission() {
        GarageCar first = owned("BCD123");
        GarageCar second = owned("XYZ789");
        when(cars.listByOwner(owner)).thenReturn(List.of(first, second));
        service.deleteAll(owner);
        verify(reports).deleteByCar(first.getId());
        verify(reminders).deleteByCar(second.getId());
        verify(cars).delete(first);
        verify(cars).delete(second);
        verify(consents).deleteById(eq(owner));
    }
}
