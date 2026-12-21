package ai.motoria.coverage.service;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.port.CertificationStatusPort;
import ai.motoria.common.port.InspectionFindingsPort;
import ai.motoria.common.port.ListingInspectionPort;
import ai.motoria.common.port.ListingInspectionSnapshot;
import ai.motoria.common.port.ListingSalePort;
import ai.motoria.common.port.ListingSaleSnapshot;
import ai.motoria.common.port.ListingTrustSealPort;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.common.port.VerificationReportPort;
import ai.motoria.coverage.domain.PreexistingPolicy;
import ai.motoria.coverage.domain.RuleEvent;
import ai.motoria.coverage.domain.VehicleInfo;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Builds the frozen copy of the vehicle of a request (design D2) from a Motoria listing or a delivered verification
 * report, the failures the inspection recorded and the contact type for the remuneration (design D5).
 */
@ApplicationScoped
public class VehicleResolver {

    @Inject
    ListingSalePort listingSalePort;

    @Inject
    ListingInspectionPort listingInspectionPort;

    @Inject
    VehicleRegistryPort vehicleRegistryPort;

    @Inject
    ListingTrustSealPort trustSealPort;

    @Inject
    CertificationStatusPort certificationStatusPort;

    @Inject
    VerificationReportPort verificationReportPort;

    @Inject
    InspectionFindingsPort inspectionFindingsPort;

    /**
     * @param key        vehicle key of the one-open-request rule: the plate when known, otherwise the listing
     * @param failures   recorded failures as {@code CATEGORY:ITEM}, or null
     * @param contact    contact type: with the Trust Verified seal, qualified (certificate or delivered report) or basic
     * @param category   listing category (CAR, RV, ...) when known; null for a report or a car registered by hand
     */
    public record Resolved(String key, VehicleInfo vehicle, UUID listingId, String externalUrl,
                           UUID verificationOrderId, String failures, RuleEvent contact, String category) {

        public Resolved(String key, VehicleInfo vehicle, UUID listingId, String externalUrl, UUID verificationOrderId,
                        String failures, RuleEvent contact) {
            this(key, vehicle, listingId, externalUrl, verificationOrderId, failures, contact, null);
        }

        public boolean isMotorhome() {
            return "RV".equals(category);
        }
    }

    public Optional<Resolved> fromListing(UUID listingId, Instant now) {
        Optional<ListingSaleSnapshot> sale = listingSalePort.findSale(listingId)
                .filter(value -> value.status() == ListingStatus.PUBLISHED || value.status() == ListingStatus.SOLD);
        if (sale.isEmpty()) {
            return Optional.empty();
        }
        ListingSaleSnapshot listing = sale.get();
        Optional<VehicleSnapshot> vehicle = listing.vehicleId() == null ? Optional.empty()
                : vehicleRegistryPort.findVehicle(listing.vehicleId());
        Optional<ListingInspectionSnapshot> inspection = listingInspectionPort.findForInspection(listingId);
        Integer mileage = inspection.map(ListingInspectionSnapshot::mileage).orElse(null);
        String category = inspection.map(ListingInspectionSnapshot::category).orElse(null);
        String plate = vehicle.map(VehicleSnapshot::plate).orElse(null);
        VehicleInfo info = new VehicleInfo(plate, vehicle.flatMap(value -> value.attribute("VIN"))
                .map(VehicleInfo::partialVin).orElse(null), listing.brand(), listing.model(), listing.modelYear(),
                mileage, now);
        String failures = failures(inspectionFindingsPort.forListing(listingId));
        RuleEvent contact;
        if (trustSealPort.find(listingId).map(ListingTrustSealPort.TrustSealSnapshot::active).orElse(false)) {
            contact = RuleEvent.TRUST_VERIFIED_CONTACT;
        } else if (certificationStatusPort.findCurrentByListing(listingId).map(cert -> cert.isActiveAt(now))
                .orElse(false)) {
            contact = RuleEvent.QUALIFIED_CONTACT;
        } else {
            contact = RuleEvent.BASIC_CONTACT;
        }
        return Optional.of(new Resolved(key(plate, listingId), info, listingId, null, null, failures, contact,
                category));
    }

    public Optional<Resolved> fromReport(UUID orderId, UUID buyerId, Instant now) {
        return verificationReportPort.findDelivered(orderId, buyerId).map(report -> fromDelivered(report, now));
    }

    /** A report shared by link (design D13): whoever reads it may ask the broker about that car. */
    public Optional<Resolved> fromSharedReport(String token, Instant now) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        // The reader is not the owner of the order: the request keeps the car, not a link to someone else's order.
        return verificationReportPort.findShared(token.strip(), now).map(report -> fromDelivered(report, now))
                .map(found -> new Resolved(found.key(), found.vehicle(), null, found.externalUrl(), null,
                        found.failures(), found.contact(), null));
    }

    /** The public certification report of a listing: only while the certificate is current. */
    public Optional<Resolved> fromCertificationReport(UUID inspectionId, Instant now) {
        return certificationStatusPort.findByInspection(inspectionId)
                .filter(cert -> cert.isActiveAt(now) && cert.listingId() != null)
                .flatMap(cert -> fromListing(cert.listingId(), now));
    }

    /** A car registered by hand in «Mi Garaje»: what the client typed, keyed by the plate. */
    public Optional<Resolved> manual(String plate, String brand, String model, Integer year, Instant now) {
        if (plate == null || plate.replaceAll("[^A-Za-z0-9]", "").isEmpty()) {
            return Optional.empty();
        }
        String clean = plate.strip().toUpperCase(Locale.ROOT);
        VehicleInfo info = new VehicleInfo(clean, null, blankToNull(brand), blankToNull(model), year, null, now);
        return Optional.of(new Resolved(key(clean, null), info, null, null, null, null, RuleEvent.BASIC_CONTACT));
    }

    private Resolved fromDelivered(VerificationReportPort.DeliveredReport report, Instant now) {
        Optional<VehicleSnapshot> vehicle = report.vehicleId() == null ? Optional.empty()
                : vehicleRegistryPort.findVehicle(report.vehicleId());
        VehicleInfo info = new VehicleInfo(report.plate(),
                vehicle.flatMap(value -> value.attribute("VIN")).map(VehicleInfo::partialVin).orElse(null),
                vehicle.flatMap(value -> value.attribute("BRAND")).orElse(null),
                vehicle.flatMap(value -> value.attribute("MODEL")).orElse(null),
                vehicle.flatMap(value -> value.attribute("YEAR")).map(VehicleResolver::year).orElse(null),
                null, now);
        String failures = failures(inspectionFindingsPort.forInspection(report.inspectionId()));
        return new Resolved(key(report.plate(), null), info, null, report.listingUrl(), report.orderId(), failures,
                RuleEvent.QUALIFIED_CONTACT);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    public String failuresOfListing(UUID listingId) {
        return failures(inspectionFindingsPort.forListing(listingId));
    }

    static String failures(List<InspectionFindingsPort.MechanicalFinding> findings) {
        return PreexistingPolicy.format(findings.stream()
                .map(finding -> new PreexistingPolicy.Failure(finding.category(), finding.item())).toList());
    }

    static String key(String plate, UUID listingId) {
        if (plate != null && !plate.isBlank()) {
            return "P:" + plate.strip().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
        }
        return "L:" + listingId;
    }

    private static Integer year(String value) {
        try {
            return Integer.valueOf(value.strip());
        } catch (NumberFormatException exception) {
            return null;
        }
    }
}
