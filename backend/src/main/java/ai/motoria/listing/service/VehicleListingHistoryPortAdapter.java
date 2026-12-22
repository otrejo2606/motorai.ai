package ai.motoria.listing.service;

import ai.motoria.common.port.VehicleListingHistoryPort;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.repository.ListingRepository;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Implementation of {@link VehicleListingHistoryPort} (add-informe-vehiculo): the listings of a vehicle for the history
 * of the «Informe Motoria». Read only; who may read what is decided by the report.
 */
@ApplicationScoped
public class VehicleListingHistoryPortAdapter implements VehicleListingHistoryPort {

    static final int MAX_LISTINGS = 50;
    static final int MAX_SAMPLES = 20_000;

    @Inject
    ListingRepository listingRepository;

    @Override
    @Transactional
    public Optional<ListingRecord> findListing(UUID listingId) {
        if (listingId == null) {
            return Optional.empty();
        }
        return listingRepository.findByIdOptional(listingId).map(VehicleListingHistoryPortAdapter::record);
    }

    @Override
    @Transactional
    public List<ListingRecord> listByVehicle(UUID vehicleId) {
        if (vehicleId == null) {
            return List.of();
        }
        return listingRepository.find("vehicleId = ?1", Sort.ascending("createdAt").and("id"), vehicleId)
                .page(0, MAX_LISTINGS).list().stream()
                .map(VehicleListingHistoryPortAdapter::record).toList();
    }

    @Override
    @Transactional
    @SuppressWarnings("unchecked")
    public List<MileageSample> mileageSamples(String countryCode) {
        if (countryCode == null) {
            return List.of();
        }
        List<Object[]> rows = listingRepository.getEntityManager().createNativeQuery("""
                        SELECT category, brand, model, body_type, model_year, mileage,
                               CAST(EXTRACT(YEAR FROM COALESCE(published_at, created_at)) AS integer)
                        FROM listing.listing
                        WHERE country_code = ?1 AND status IN ('PUBLISHED', 'SOLD')
                          AND model_year IS NOT NULL AND mileage IS NOT NULL AND mileage >= 0
                        ORDER BY COALESCE(published_at, created_at) DESC""")
                .setParameter(1, countryCode)
                .setMaxResults(MAX_SAMPLES)
                .getResultList();
        return rows.stream()
                .map(row -> new MileageSample((String) row[0], (String) row[1], (String) row[2],
                        (String) row[3], ((Number) row[4]).intValue(), ((Number) row[5]).intValue(),
                        ((Number) row[6]).intValue()))
                .toList();
    }

    static ListingRecord record(Listing listing) {
        return new ListingRecord(listing.getId(), listing.getPublicCode(), listing.getSellerId(),
                listing.getVehicleId(), listing.getCountryCode(), listing.getStatus().name(),
                listing.getCategory().name(),
                listing.getTechnicalSpecs().bodyType() == null ? null : listing.getTechnicalSpecs().bodyType().name(),
                listing.getBrand(),
                listing.getModel(), listing.getModelYear(), listing.getMileage(), listing.getPrice(),
                listing.getCurrency(), listing.getPreviousPrice(), listing.getPriceDroppedAt(), listing.getTaxPaid(),
                listing.getInspectionCurrent(), listing.getPlateLastDigit(), listing.getCreatedAt(),
                listing.getPublishedAt(), listing.getSoldAt(), listing.getUpdatedAt());
    }
}
