package ai.motoria.vehicle.service;

import ai.motoria.common.port.FiscalDeviation;
import ai.motoria.common.port.VehicleFiscalValuePort;
import ai.motoria.vehicle.domain.FiscalValueSource;
import ai.motoria.vehicle.repository.VehicleFiscalValueRepository;
import ai.motoria.vehicle.repository.VehicleRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/**
 * Fiscal value for the other modules (add-valor-fiscal-estadisticas): the notary stores the one it confirms, and reads
 * the expected deviation of similar vehicles. Internal data, never shown to the public.
 */
@ApplicationScoped
public class VehicleFiscalValuePortAdapter implements VehicleFiscalValuePort {

    @Inject
    VehicleFiscalValueRepository fiscalValueRepository;

    @Inject
    VehicleRepository vehicleRepository;

    @Inject
    FiscalStatsService fiscalStatsService;

    @Override
    @Transactional
    public void recordNotaryFiscalValue(UUID vehicleId, BigDecimal amountCrc, LocalDate observedOn, String reference) {
        if (vehicleId == null || amountCrc == null || amountCrc.signum() <= 0 || observedOn == null
                || vehicleRepository.findByIdOptional(vehicleId).isEmpty()) {
            return;
        }
        fiscalValueRepository.upsert(vehicleId, amountCrc, FiscalValueSource.NOTARY, observedOn, reference);
        fiscalStatsService.invalidate();
    }

    @Override
    public Optional<FiscalDeviation> expectedDeviation(String countryCode, String brand, String model,
                                                       Integer modelYear) {
        return fiscalStatsService.expectedDeviation(countryCode, brand, model, modelYear);
    }
}
