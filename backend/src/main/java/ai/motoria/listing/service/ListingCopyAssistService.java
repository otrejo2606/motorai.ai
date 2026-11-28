package ai.motoria.listing.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.port.ListingCopyPort;
import ai.motoria.common.port.ListingCopyRequest;
import ai.motoria.common.port.ListingCopySuggestion;
import ai.motoria.common.port.VehicleAttributeSnapshot;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.listing.domain.EquipmentLabels;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.dto.CopySuggestionResponse;
import ai.motoria.listing.mapper.ListingMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Title and description assistant (task 4.4): only verified public registry data and the seller's declared data are
 * sent to the model. The result is a suggestion; nothing is written to the listing.
 * The declared equipment goes as readable labels of the catalog toggles and of the technical sheet
 * (add-caracteristicas-vehiculo, design D8); the free extra text, marchamo and RTV are not sent.
 */
@ApplicationScoped
public class ListingCopyAssistService {

    @Inject
    ListingAccess listingAccess;

    @Inject
    VehicleRegistryPort vehicleRegistryPort;

    @Inject
    ListingCopyPort listingCopyPort;

    @Audited
    public CopySuggestionResponse suggest(UUID listingId, String language) {
        Listing listing = listingAccess.find(listingId);
        listingAccess.assertOwner(listing);
        Map<String, String> registry = new LinkedHashMap<>();
        vehicleRegistryPort.findVehicle(listing.getVehicleId())
                .map(VehicleSnapshot::attributes)
                .ifPresent(attributes -> {
                    for (VehicleAttributeSnapshot attribute : attributes) {
                        if (attribute.verified() && ListingMapper.PUBLIC_ATTRIBUTES.contains(attribute.key())) {
                            registry.put(attribute.key(), attribute.value());
                        }
                    }
                });
        ListingCopySuggestion suggestion = listingCopyPort.suggest(new ListingCopyRequest(
                listing.getId(),
                language,
                registry,
                listing.getMileage(),
                listing.getTransmission() == null ? null : listing.getTransmission().name(),
                listing.getProvince() == null ? null : listing.getProvince().name(),
                EquipmentLabels.featureLabels(listing.getFeatures()),
                EquipmentLabels.specLabels(listing.getTechnicalSpecs()),
                listing.getMaintenanceHistory(),
                listing.isNegotiable(),
                listing.getPrice()));
        return new CopySuggestionResponse(suggestion.inferenceId(), suggestion.title(), suggestion.description());
    }
}
