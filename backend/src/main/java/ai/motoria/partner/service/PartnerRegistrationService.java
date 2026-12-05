package ai.motoria.partner.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.partner.domain.Partner;
import ai.motoria.partner.dto.PartnerProfileRequest;
import ai.motoria.partner.dto.PartnerResponse;
import ai.motoria.partner.exception.PartnerErrorCodes;
import ai.motoria.partner.mapper.PartnerMapper;
import ai.motoria.partner.repository.PartnerRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.List;

/**
 * Self-registration of a partner (red-aliados "Registro y habilitacion"): any authenticated user registers a business
 * and it stays PENDING until an ADMIN approves it.
 */
@ApplicationScoped
public class PartnerRegistrationService {

    @Inject
    PartnerRepository partnerRepository;

    @Inject
    PartnerMapper partnerMapper;

    @Inject
    CurrentUser currentUser;

    @Audited
    @Transactional
    public PartnerResponse register(PartnerProfileRequest request) {
        Partner partner;
        try {
            partner = Partner.register(currentUser.id(), partnerMapper.toProfile(request));
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException(PartnerErrorCodes.PARTNER_INVALID_DATA, exception.getMessage());
        }
        partnerRepository.persist(partner);
        return partnerMapper.toResponse(partner);
    }

    @Transactional
    public List<PartnerResponse> mine() {
        return partnerRepository.listByApplicant(currentUser.id()).stream()
                .map(partnerMapper::toResponse)
                .toList();
    }
}
