package ai.motoria.inspection.service;

import ai.motoria.common.port.InspectionFindingsPort;
import ai.motoria.common.port.VehicleInspectionHistoryPort;
import ai.motoria.inspection.domain.FindingStatus;
import ai.motoria.inspection.domain.Inspection;
import ai.motoria.inspection.domain.InspectionStatus;
import ai.motoria.inspection.domain.ReadingSource;
import ai.motoria.inspection.domain.TiveCard;
import ai.motoria.inspection.domain.TiveCardStatus;
import ai.motoria.inspection.domain.TiveData;
import ai.motoria.inspection.repository.DamageFindingRepository;
import ai.motoria.inspection.repository.InspectionRepository;
import ai.motoria.inspection.repository.OdometerReadingRepository;
import ai.motoria.inspection.repository.TiveCardRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.logging.Log;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Implementation of {@link VehicleInspectionHistoryPort} (add-informe-vehiculo): completed inspections, measured
 * odometer readings, the confirmed TIVE card of a vehicle (with both odometers it prints) and, apart, the card that
 * still waits for the analyst. Read only.
 */
@ApplicationScoped
public class VehicleInspectionHistoryPortAdapter implements VehicleInspectionHistoryPort {

    static final int MAX_INSPECTIONS = 30;
    static final int MAX_READINGS = 100;
    private static final List<ReadingSource> MEASURED = List.of(ReadingSource.AI_PHOTO, ReadingSource.ANALYST);

    @Inject
    InspectionRepository inspectionRepository;

    @Inject
    OdometerReadingRepository odometerReadingRepository;

    @Inject
    DamageFindingRepository damageFindingRepository;

    @Inject
    TiveCardRepository tiveCardRepository;

    @Inject
    InspectionFindingsPort inspectionFindingsPort;

    @Inject
    ObjectMapper objectMapper;

    @Override
    @Transactional
    public List<InspectionRecord> completedByVehicle(UUID vehicleId) {
        if (vehicleId == null) {
            return List.of();
        }
        return inspectionRepository.find("vehicleId = :vehicle and status = :status", Sort.ascending("decidedAt"),
                        Parameters.with("vehicle", vehicleId).and("status", InspectionStatus.COMPLETED))
                .page(0, MAX_INSPECTIONS).list().stream().map(this::record).toList();
    }

    @Override
    @Transactional
    public List<OdometerPoint> measuredOdometer(UUID vehicleId) {
        if (vehicleId == null) {
            return List.of();
        }
        return odometerReadingRepository.find("vehicleId = :vehicle and confirmed = true and source in :sources",
                        Sort.ascending("observedAt"),
                        Parameters.with("vehicle", vehicleId).and("sources", MEASURED))
                .page(0, MAX_READINGS).list().stream()
                .map(reading -> new OdometerPoint(reading.getInspectionId(), reading.getReadingKm(),
                        reading.getSource().name(), reading.getObservedAt()))
                .toList();
    }

    @Override
    @Transactional
    public Optional<TechnicalReview> latestTechnicalReview(UUID vehicleId, List<UUID> listingIds) {
        List<UUID> listings = listingIds == null ? List.of() : listingIds;
        if (vehicleId == null && listings.isEmpty()) {
            return Optional.empty();
        }
        List<TiveCard> cards = listings.isEmpty()
                ? tiveCardRepository.list("status = :status and vehicleId = :vehicle",
                        Parameters.with("status", TiveCardStatus.CONFIRMED).and("vehicle", vehicleId))
                : tiveCardRepository.list("status = :status and (vehicleId = :vehicle or listingId in :listings)",
                        Parameters.with("status", TiveCardStatus.CONFIRMED).and("vehicle", vehicleId)
                                .and("listings", listings));
        return cards.stream()
                .filter(card -> card.getInspectionDate() != null)
                .max(Comparator.comparing(TiveCard::getInspectionDate))
                .map(card -> new TechnicalReview(card.getInspectionDate(), card.getValidUntil(),
                        card.getOutcome() == null ? null : card.getOutcome().name(), card.getOdometerKm(),
                        read(card.getConfirmed()).map(TiveData::previousOdometerKm).orElse(null),
                        card.getReviewedAt()));
    }

    @Override
    @Transactional
    public Optional<UnconfirmedReview> pendingTechnicalReview(UUID listingId) {
        if (listingId == null) {
            return Optional.empty();
        }
        return tiveCardRepository.findPending(listingId).flatMap(card -> read(card.getExtracted())
                .filter(data -> data.odometerKm() != null)
                .map(data -> new UnconfirmedReview(data.inspectionDate(), data.odometerKm(),
                        data.previousOdometerKm(), card.getSource(), card.getCreatedAt())));
    }

    /** The data of a card as stored (confirmed or read); empty when it cannot be read. */
    Optional<TiveData> read(String json) {
        if (json == null || json.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.ofNullable(objectMapper.readValue(json, TiveData.class));
        } catch (JsonProcessingException | IllegalArgumentException exception) {
            Log.warn("inspection.tive.unreadable in the vehicle history");
            return Optional.empty();
        }
    }

    private InspectionRecord record(Inspection inspection) {
        List<InspectionFindingsPort.MechanicalFinding> findings =
                inspectionFindingsPort.forInspection(inspection.getId());
        int fails = (int) findings.stream().filter(finding -> "FAIL".equals(finding.outcome())).count();
        int damages = (int) damageFindingRepository.listByInspection(inspection.getId()).stream()
                .filter(damage -> damage.getStatus() == FindingStatus.CONFIRMED).count();
        List<String> categories = findings.stream().map(InspectionFindingsPort.MechanicalFinding::category)
                .distinct().sorted().toList();
        return new InspectionRecord(inspection.getId(), inspection.getListingId(), inspection.getMode().name(),
                inspection.getFinalLevel() == null ? null : inspection.getFinalLevel().name(),
                inspection.getDecidedAt() != null ? inspection.getDecidedAt() : inspection.getUpdatedAt(),
                fails, findings.size() - fails, damages, categories);
    }
}
