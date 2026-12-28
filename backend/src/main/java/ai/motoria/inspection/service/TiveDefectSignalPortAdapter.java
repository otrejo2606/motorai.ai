package ai.motoria.inspection.service;

import ai.motoria.common.port.TiveDefectSignalPort;
import ai.motoria.inspection.domain.TiveCard;
import ai.motoria.inspection.domain.TiveData;
import ai.motoria.inspection.repository.TiveCardRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * add-marketplace-accesorios: the defects of the latest confirmed TIVE card, for the warnings of the marketplace.
 * Without card number, VIN or plate.
 */
@ApplicationScoped
public class TiveDefectSignalPortAdapter implements TiveDefectSignalPort {

    @Inject
    TiveCardRepository cards;

    @Inject
    TiveCardService tiveCardService;

    @Override
    @Transactional
    public Optional<DefectSignal> forListing(UUID listingId) {
        if (listingId == null) {
            return Optional.empty();
        }
        return cards.findConfirmed(listingId).flatMap(this::signal);
    }

    @Override
    @Transactional
    public Optional<DefectSignal> forPlate(String plateKey) {
        if (plateKey == null || plateKey.isBlank()) {
            return Optional.empty();
        }
        return cards.findConfirmedByPlate(plateKey.strip().toUpperCase(Locale.ROOT)).flatMap(this::signal);
    }

    private Optional<DefectSignal> signal(TiveCard card) {
        TiveData data = tiveCardService.data(card);
        List<Defect> defects = data.defects().stream()
                .map(defect -> new Defect(defect.code(), defect.group(), defect.description(),
                        defect.rating() == null ? null : defect.rating().name()))
                .toList();
        if (defects.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new DefectSignal(card.getListingId(),
                data.inspectionDate() != null ? data.inspectionDate() : card.getInspectionDate(), data.brand(),
                data.style(), data.model(), data.modelYear(), defects));
    }
}
