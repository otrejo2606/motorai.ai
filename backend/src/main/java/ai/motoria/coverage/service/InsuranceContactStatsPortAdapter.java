package ai.motoria.coverage.service;

import ai.motoria.common.port.InsuranceContactStatsPort;
import ai.motoria.coverage.domain.CoverageProduct;
import ai.motoria.coverage.domain.RequestOrigin;
import ai.motoria.coverage.repository.PartnerRequestRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.Arrays;

/** Implementation of {@link InsuranceContactStatsPort} (add-mi-garaje): insurance requests per origin. */
@ApplicationScoped
public class InsuranceContactStatsPortAdapter implements InsuranceContactStatsPort {

    @Inject
    PartnerRequestRepository repository;

    @Override
    @Transactional
    public long countInsuranceContacts(String origin) {
        if (origin == null || Arrays.stream(RequestOrigin.values()).noneMatch(value -> value.name().equals(origin))) {
            return 0;
        }
        return repository.count("product = ?1 and origin = ?2", CoverageProduct.INSURANCE, RequestOrigin.valueOf(origin));
    }
}
