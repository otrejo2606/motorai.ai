package ai.motoria.parts.dto;

import ai.motoria.parts.domain.DriveRequirement;
import ai.motoria.parts.domain.FitStatus;
import ai.motoria.parts.service.CompatibilityEngine;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Views of «Accesorios para su carro» (add-accesorios-compatibles). The profile never carries the plate, the garage car
 * id nor registry data: only what fitting needs.
 */
public final class FitViews {

    private FitViews() {
    }

    /**
     * Where each fact of the profile comes from, for «¿Cómo sabemos que calza?».
     *
     * @param model      GARAGE, LISTING or MANUAL
     * @param drivetrain LISTING, SPEC (Motoria's model data), MANUAL or null (unknown)
     * @param tire       GARAGE, FITMENT, SPEC, MANUAL or null
     * @param wheel      SPEC or null
     */
    public record Sources(String model, String drivetrain, String body, String tire, String wheel) {
    }

    /** The vehicle as the compatibility engine sees it. */
    public record Profile(String source, String title, String makeCode, String makeName, String modelCode,
                          String modelName, Integer year, String drivetrain, String bodyType, String tireSize,
                          String tireSizeLabel, String boltPattern, BigDecimal centerBoreMm, String photoUrl,
                          Sources sources) {
    }

    /** An offer with its verdict for the vehicle. */
    public record FitOffer(PartsViews.Offer offer, FitStatus status, List<CompatibilityEngine.Reason> reasons) {
    }

    /**
     * A section of the page (4x4 y off-road, llantas, aros…).
     *
     * @param count products that fit (green or amber)
     * @param total products listed (those that fit plus those to confirm with the store), for the pages
     * @param noFit wheels only: a few that do not fit, marked, so the buyer learns their bolt pattern
     */
    public record Section(String code, int count, int total, int page, int size, List<FitOffer> items,
                          List<FitOffer> noFit) {
    }

    public record KitLine(PartsViews.Offer offer, int quantity, FitStatus status,
                          List<CompatibilityEngine.Reason> reasons, BigDecimal lineTotal, BigDecimal discount) {
    }

    /** A kit for the vehicle with its live price: every item active, in stock and fitting. */
    public record Kit(UUID id, String name, String description, BigDecimal discountPct, List<KitLine> items,
                      BigDecimal listTotal, BigDecimal discount, BigDecimal total, int stores) {
    }

    public record ForVehicle(Profile profile, int total, List<Section> sections, List<Kit> kits) {
    }

    public record WheelSpec(UUID id, String make, String makeName, String model, String modelName, int yearFrom,
                            int yearTo, String boltPattern, BigDecimal centerBoreMm, Integer offsetMin,
                            Integer offsetMax, String drivetrain, String bodyType, String tireSize) {
    }

    /** An item of a kit in the backoffice, with what makes the kit unavailable. */
    public record KitItem(UUID offerId, int quantity, String title, UUID storeId, String storeName, BigDecimal price,
                          String status, int stock, boolean available) {
    }

    public record KitAdmin(UUID id, String name, String description, BigDecimal discountPct, boolean active,
                           DriveRequirement targetDrive, List<String> targetBodyTypes, String targetMake,
                           String targetModel, Integer yearFrom, Integer yearTo, int sortOrder, List<KitItem> items,
                           BigDecimal listTotal, BigDecimal discount, boolean available,
                           List<KitService> services) {
    }

    /** add-servicios-carro: a service of a mixed pack, named by the services module (null when it no longer exists). */
    public record KitService(UUID serviceId, String title) {
    }
}
