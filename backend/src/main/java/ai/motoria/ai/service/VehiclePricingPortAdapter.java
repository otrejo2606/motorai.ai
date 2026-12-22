package ai.motoria.ai.service;

import ai.motoria.ai.repository.RunningCostRepository;
import ai.motoria.common.exception.MotoriaException;
import ai.motoria.common.port.VehiclePricingPort;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * Implementation of {@link VehiclePricingPort} (add-informe-vehiculo): the fair price already computed (and cached) by
 * {@link FairPriceService} and the running cost an ADMIN loaded. Nothing new is estimated.
 */
@ApplicationScoped
public class VehiclePricingPortAdapter implements VehiclePricingPort {

    @Inject
    FairPriceService fairPriceService;

    @Inject
    RunningCostRepository runningCostRepository;

    @Override
    public Optional<FairPrice> fairPrice(UUID listingId) {
        if (listingId == null) {
            return Optional.empty();
        }
        FairPriceResult result;
        try {
            result = fairPriceService.estimate(listingId);
        } catch (MotoriaException exception) {
            // Not published (or gone): the report simply has no fair price.
            return Optional.empty();
        } catch (RuntimeException exception) {
            Log.warnv("Fair price not available for the vehicle report of listing {0}: {1}", listingId,
                    exception.getClass().getSimpleName());
            return Optional.empty();
        }
        FairPriceEstimate estimate = result.estimate();
        return Optional.of(new FairPrice(estimate.status().name(), estimate.currency(), estimate.price(),
                estimate.low(), estimate.center(), estimate.high(),
                estimate.position() == null ? null : estimate.position().name(),
                estimate.confidenceLevel().name(), estimate.ownComparables() + estimate.soldComparables(),
                FairPriceModel.VERSION, result.computedAt()));
    }

    @Override
    @Transactional
    public Optional<RunningCost> runningCost(String countryCode, String brand, String model, Integer modelYear) {
        if (countryCode == null || brand == null || model == null || modelYear == null) {
            return Optional.empty();
        }
        return runningCostRepository.findFor(countryCode, brand, model, modelYear)
                .map(cost -> new RunningCost(cost.getKmPerLiter(), cost.getMaintenancePerYear(), cost.getCurrency(),
                        cost.getSourceName(), cost.getSourceDate()));
    }
}
