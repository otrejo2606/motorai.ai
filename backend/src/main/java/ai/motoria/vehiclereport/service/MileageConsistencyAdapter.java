package ai.motoria.vehiclereport.service;

import ai.motoria.common.port.MileageConsistencyPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Optional;
import java.util.UUID;

/** {@link MileageConsistencyPort} with the same rule as the «por verificar» chip of the listing page. */
@ApplicationScoped
public class MileageConsistencyAdapter implements MileageConsistencyPort {

    @Inject
    VehicleReportService reportService;

    @Override
    public Optional<String> openInconsistency(UUID listingId) {
        return listingId == null ? Optional.empty() : reportService.mileageVerifyReason(listingId);
    }
}
