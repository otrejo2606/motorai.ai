package ai.motoria.garage.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.CatalogEntry;
import ai.motoria.common.port.CatalogPort;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.common.port.VerificationReportPort;
import ai.motoria.garage.domain.GarageCar;
import ai.motoria.garage.domain.GaragePlate;
import ai.motoria.garage.domain.GarageReport;
import ai.motoria.garage.domain.GarageReportKind;
import ai.motoria.garage.domain.GarageReportSource;
import ai.motoria.garage.domain.ReminderConsent;
import ai.motoria.garage.domain.ReminderKind;
import ai.motoria.garage.dto.GarageRequests;
import ai.motoria.garage.dto.GarageViews;
import ai.motoria.garage.exception.GarageErrorCodes;
import ai.motoria.garage.repository.GarageCarRepository;
import ai.motoria.garage.repository.GarageReminderRepository;
import ai.motoria.garage.repository.GarageReportRepository;
import ai.motoria.garage.repository.ReminderConsentRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * «Mi Garaje» of the signed-in person (add-mi-garaje): register cars without publishing them, keep their dated reports,
 * declare the insurance expiry and give or withdraw the permission for reminders. Another person's car answers 404.
 * Deleting a car deletes its reports and reminders; deleting the garage also deletes the permission.
 */
@ApplicationScoped
public class GarageService {

    /** Insurance dates further back than this are a typing error, not a policy. */
    static final int MAX_PAST_YEARS = 1;
    static final int MAX_FUTURE_YEARS = 3;

    @Inject
    GarageCarRepository cars;

    @Inject
    GarageReportRepository reports;

    @Inject
    GarageReminderRepository reminders;

    @Inject
    ReminderConsentRepository consents;

    @Inject
    GarageReportLinker linker;

    @Inject
    CatalogPort catalogPort;

    @Inject
    VerificationReportPort verificationReportPort;

    @Inject
    VehicleRegistryPort vehicleRegistryPort;

    @Inject
    GarageSettings settings;

    /** The garage, with the reports found since the last visit linked. */
    @Transactional
    public GarageViews.Garage mine(UUID ownerId) {
        LocalDate today = today();
        List<GarageCar> owned = cars.listByOwner(ownerId);
        Map<UUID, List<GarageReport>> byCar = rowsByCar(owned);
        List<GarageViews.Car> views = new ArrayList<>();
        for (GarageCar car : owned) {
            List<GarageReport> rows = linker.link(car, byCar.getOrDefault(car.getId(), List.of()));
            views.add(view(car, rows, today));
        }
        return new GarageViews.Garage(views, consent(ownerId), settings.maxCars(), settings.daysBefore());
    }

    @Transactional
    public GarageViews.Car create(UUID ownerId, GarageRequests.SaveCar request) {
        String plate = plate(request.plate());
        if (cars.countByOwner(ownerId) >= settings.maxCars()) {
            throw new BusinessRuleException(GarageErrorCodes.GARAGE_TOO_MANY_CARS,
                    "A garage holds at most " + settings.maxCars() + " cars");
        }
        requireNewPlate(ownerId, GaragePlate.key(plate), null);
        GarageCar car = GarageCar.register(ownerId, settings.country(), plate);
        describe(car, request);
        cars.persist(car);
        List<GarageReport> rows = linker.link(car, List.of());
        Log.infov("garage.car.registered reports={0}", rows.size());
        return view(car, rows, today());
    }

    @Transactional
    public GarageViews.Car update(UUID ownerId, UUID carId, GarageRequests.SaveCar request) {
        GarageCar car = owned(ownerId, carId);
        String plate = plate(request.plate());
        requireNewPlate(ownerId, GaragePlate.key(plate), carId);
        describe(car, request);
        List<GarageReport> rows;
        if (car.changePlate(plate)) {
            // The reports of the old plate belong to another car.
            reports.deleteByCar(carId);
            rows = linker.link(car, List.of());
        } else {
            rows = reports.listByCars(List.of(carId));
        }
        return view(car, rows, today());
    }

    @Transactional
    public void delete(UUID ownerId, UUID carId) {
        GarageCar car = owned(ownerId, carId);
        reports.deleteByCar(carId);
        reminders.deleteByCar(carId);
        cars.delete(car);
        Log.info("garage.car.deleted");
    }

    /** Deletes every car, report, reminder and the permission of the person. */
    @Transactional
    public void deleteAll(UUID ownerId) {
        for (GarageCar car : cars.listByOwner(ownerId)) {
            reports.deleteByCar(car.getId());
            reminders.deleteByCar(car.getId());
            cars.delete(car);
        }
        consents.deleteById(ownerId);
        Log.info("garage.deleted");
    }

    @Transactional
    public GarageViews.Car saveInsurance(UUID ownerId, UUID carId, GarageRequests.SaveInsurance request) {
        GarageCar car = owned(ownerId, carId);
        LocalDate today = today();
        LocalDate expiresOn = request.expiresOn();
        if (expiresOn.isBefore(today.minusYears(MAX_PAST_YEARS)) || expiresOn.isAfter(today.plusYears(MAX_FUTURE_YEARS))) {
            throw new InvalidRequestException(GarageErrorCodes.GARAGE_INSURANCE_DATE,
                    "The expiry date must be within a year back and three years ahead");
        }
        car.declareInsurance(expiresOn, request.insurer());
        return view(car, reports.listByCars(List.of(carId)), today);
    }

    @Transactional
    public GarageViews.Car clearInsurance(UUID ownerId, UUID carId) {
        GarageCar car = owned(ownerId, carId);
        car.clearInsurance();
        return view(car, reports.listByCars(List.of(carId)), today());
    }

    /** Hides a report from the garage; it is not linked again (the report itself stays in its module). */
    @Transactional
    public GarageViews.Car removeReport(UUID ownerId, UUID carId, UUID reportId) {
        GarageCar car = owned(ownerId, carId);
        GarageReport report = reports.findByIdOptional(reportId)
                .filter(row -> row.getCarId().equals(carId) && !row.isRemoved())
                .orElseThrow(() -> new NotFoundException(GarageErrorCodes.GARAGE_REPORT_NOT_FOUND, "Report not found"));
        report.remove(Instant.now());
        return view(car, reports.listByCars(List.of(carId)), today());
    }

    /**
     * «Guardar en Mi Garaje» from «Mis verificaciones»: the delivered order goes to the car with the same plate; without
     * one, the car is registered with what the registry says about it (make, model and year when known).
     */
    @Transactional
    public GarageViews.Car saveVerification(UUID ownerId, UUID orderId) {
        VerificationReportPort.DeliveredReport delivered = verificationReportPort.findDelivered(orderId, ownerId)
                .orElseThrow(() -> new NotFoundException(GarageErrorCodes.GARAGE_REPORT_NOT_FOUND,
                        "Delivered verification not found"));
        String plate = GaragePlate.normalize(delivered.plate());
        if (!GaragePlate.isValid(plate)) {
            throw new InvalidRequestException(GarageErrorCodes.GARAGE_INVALID_PLATE, "Invalid plate");
        }
        Optional<GarageCar> found = cars.findByOwnerAndPlateKey(ownerId, GaragePlate.key(plate));
        GarageCar car;
        if (found.isPresent()) {
            car = found.get();
        } else {
            if (cars.countByOwner(ownerId) >= settings.maxCars()) {
                throw new BusinessRuleException(GarageErrorCodes.GARAGE_TOO_MANY_CARS,
                        "A garage holds at most " + settings.maxCars() + " cars");
            }
            car = GarageCar.register(ownerId, settings.country(), plate);
            describeFromRegistry(car, delivered.vehicleId());
            cars.persist(car);
        }
        Optional<GarageReport> existing = reports.findLinked(car.getId(), GarageReportKind.VERIFICATION, orderId);
        if (existing.isPresent()) {
            existing.get().restore();
        } else {
            reports.persist(GarageReport.link(car.getId(), GarageReportKind.VERIFICATION, orderId, delivered.code(),
                    null, delivered.deliveredAt() == null ? Instant.now() : delivered.deliveredAt(),
                    GarageReportSource.USER));
        }
        List<GarageReport> rows = linker.link(car, reports.listByCars(List.of(car.getId())));
        return view(car, rows, today());
    }

    @Transactional
    public GarageViews.Consent changeConsent(UUID ownerId, GarageRequests.ReminderConsentChange request) {
        ReminderConsent consent = consents.findByIdOptional(ownerId).orElse(null);
        Instant now = Instant.now();
        if (request.granted()) {
            if (!settings.consentVersion().equals(request.textVersion())) {
                throw new InvalidRequestException(GarageErrorCodes.GARAGE_CONSENT_VERSION,
                        "The text of the permission changed: read it again");
            }
            if (consent == null) {
                consent = ReminderConsent.of(ownerId);
                consent.grant(request.textVersion(), now);
                consents.persist(consent);
            } else {
                consent.grant(request.textVersion(), now);
            }
            Log.infov("garage.consent.granted version={0}", request.textVersion());
        } else if (consent != null) {
            consent.withdraw(now);
            Log.info("garage.consent.withdrawn");
        }
        return consent(consent);
    }

    // ---------- helpers ----------

    GarageViews.Consent consent(UUID ownerId) {
        return consent(consents.findByIdOptional(ownerId).orElse(null));
    }

    private GarageViews.Consent consent(ReminderConsent consent) {
        if (consent == null) {
            return new GarageViews.Consent(false, null, null, null, settings.consentVersion());
        }
        return new GarageViews.Consent(consent.isGranted(), consent.getTextVersion(), consent.getAcceptedAt(),
                consent.getWithdrawnAt(), settings.consentVersion());
    }

    private GarageViews.Car view(GarageCar car, List<GarageReport> rows, LocalDate today) {
        var reminder = car.getInsuranceExpiresOn() == null ? null
                : reminders.findSent(car.getId(), ReminderKind.INSURANCE_EXPIRY, car.getInsuranceExpiresOn()).orElse(null);
        return GarageViewMapper.car(car, rows, reminder, today, settings.daysBefore());
    }

    private Map<UUID, List<GarageReport>> rowsByCar(List<GarageCar> owned) {
        List<UUID> ids = owned.stream().map(GarageCar::getId).toList();
        return reports.listByCars(ids).stream()
                .collect(Collectors.groupingBy(GarageReport::getCarId, LinkedHashMap::new, Collectors.toList()));
    }

    private GarageCar owned(UUID ownerId, UUID carId) {
        return cars.findByIdOptional(carId).filter(car -> car.belongsTo(ownerId))
                .orElseThrow(() -> new NotFoundException(GarageErrorCodes.GARAGE_CAR_NOT_FOUND, "Car not found"));
    }

    private static String plate(String value) {
        String plate = GaragePlate.normalize(value);
        if (!GaragePlate.isValid(plate)) {
            throw new InvalidRequestException(GarageErrorCodes.GARAGE_INVALID_PLATE,
                    "The plate needs 3 to 12 letters, digits or dashes, with at least one digit");
        }
        return plate;
    }

    private void requireNewPlate(UUID ownerId, String plateKey, UUID except) {
        cars.findByOwnerAndPlateKey(ownerId, plateKey)
                .filter(other -> !other.getId().equals(except))
                .ifPresent(other -> {
                    throw new BusinessRuleException(GarageErrorCodes.GARAGE_DUPLICATE_PLATE,
                            "That plate is already in your garage");
                });
    }

    /**
     * Make and model from the catalog (codes checked and named by the catalog) or typed when not in the list; make,
     * model and year are required when the owner registers the car.
     */
    private void describe(GarageCar car, GarageRequests.SaveCar request) {
        String makeCode = blankToNull(request.makeCode());
        String modelCode = makeCode == null ? null : blankToNull(request.modelCode());
        String brand = blankToNull(request.brand());
        String model = blankToNull(request.model());
        if (makeCode != null) {
            catalogPort.checkSelection(makeCode, modelCode, null, null);
            Map<String, String> names = catalogPort.describe(modelCode == null ? List.of(makeCode)
                            : List.of(makeCode, modelCode)).stream()
                    .collect(Collectors.toMap(CatalogEntry::code, CatalogEntry::name, (first, second) -> first));
            brand = names.getOrDefault(makeCode, brand);
            if (modelCode != null) {
                model = names.getOrDefault(modelCode, model);
            }
        }
        if (brand == null || model == null || request.modelYear() == null) {
            throw new InvalidRequestException(GarageErrorCodes.GARAGE_INVALID_DATA,
                    "Make, model and year are required");
        }
        try {
            car.describe(makeCode, modelCode, brand, model, request.modelYear(), request.nickname(), request.mileage(),
                    today().getYear() + 1);
            car.changeTireSize(request.tireSize());
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException(GarageErrorCodes.GARAGE_INVALID_DATA, exception.getMessage());
        }
    }

    private void describeFromRegistry(GarageCar car, UUID vehicleId) {
        Optional<VehicleSnapshot> vehicle = vehicleId == null ? Optional.empty()
                : vehicleRegistryPort.findVehicle(vehicleId);
        String brand = vehicle.flatMap(value -> value.attribute("BRAND")).orElse(null);
        String model = vehicle.flatMap(value -> value.attribute("MODEL")).orElse(null);
        Integer year = vehicle.flatMap(value -> value.attribute("YEAR")).map(GarageService::year).orElse(null);
        int maxYear = today().getYear() + 1;
        if (year != null && (year < GarageCar.MIN_YEAR || year > maxYear)) {
            year = null;
        }
        car.describe(null, null, cut(brand, 80), cut(model, 120), year, null, null, maxYear);
    }

    private static Integer year(String value) {
        try {
            return Integer.valueOf(value.strip());
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static String cut(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    LocalDate today() {
        return LocalDate.now(settings.zone());
    }
}
