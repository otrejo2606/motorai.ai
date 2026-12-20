package ai.motoria.coverage.service;

import ai.motoria.common.port.CoverageCaseLookupPort;
import ai.motoria.coverage.domain.CoverageCodes;
import ai.motoria.coverage.repository.ClaimCaseRepository;
import ai.motoria.coverage.repository.PartnerRequestRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.Locale;
import java.util.Optional;

/**
 * Implementation of {@link CoverageCaseLookupPort} (add-whatsapp-asistente): the same Spanish status texts as the
 * notices. The caller decides whether the person asking may see it.
 */
@ApplicationScoped
public class CoverageCaseLookupAdapter implements CoverageCaseLookupPort {

    @Inject
    PartnerRequestRepository requests;

    @Inject
    ClaimCaseRepository claims;

    @Override
    @Transactional
    public Optional<CaseStatus> findByCode(String code) {
        if (code == null) {
            return Optional.empty();
        }
        String normalized = code.strip().toUpperCase(Locale.ROOT);
        if (CoverageCodes.CLAIM.matcher(normalized).matches()) {
            return claims.findByCode(normalized).map(claim -> new CaseStatus(CaseKind.CLAIM, claim.getId(),
                    claim.getCode(), null, claim.getStatus().name(), StatusTexts.claim(claim.getStatus()),
                    claim.getBuyerId(), claim.getUpdatedAt()));
        }
        if (CoverageCodes.REQUEST.matcher(normalized).matches()) {
            return requests.findByCode(normalized).map(request -> new CaseStatus(CaseKind.PARTNER_REQUEST,
                    request.getId(), request.getCode(), StatusTexts.product(request.getProduct()),
                    request.getStatus().name(), StatusTexts.request(request.getProduct(), request.getStatus()),
                    request.getBuyerId(), request.getUpdatedAt()));
        }
        return Optional.empty();
    }
}
