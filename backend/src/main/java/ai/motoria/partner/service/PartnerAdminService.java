package ai.motoria.partner.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.persistence.AuditSubject;
import ai.motoria.common.persistence.UniqueViolations;
import ai.motoria.partner.domain.Partner;
import ai.motoria.partner.domain.PartnerOperator;
import ai.motoria.partner.domain.PartnerStatus;
import ai.motoria.partner.dto.ApprovePartnerRequest;
import ai.motoria.partner.dto.PartnerDetailResponse;
import ai.motoria.partner.dto.PartnerProfileRequest;
import ai.motoria.partner.dto.PartnerResponse;
import ai.motoria.partner.exception.PartnerErrorCodes;
import ai.motoria.partner.mapper.PartnerMapper;
import ai.motoria.partner.repository.PartnerOperatorRepository;
import ai.motoria.partner.repository.PartnerRepository;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Administration of the partner network (ADMIN only, F2 design D7): approval with documents and training,
 * suspension with reason, reactivation, data and operators.
 */
@ApplicationScoped
public class PartnerAdminService {

    @Inject
    PartnerRepository partnerRepository;

    @Inject
    PartnerOperatorRepository partnerOperatorRepository;

    @Inject
    PartnerQualityService partnerQualityService;

    @Inject
    PartnerSettings settings;

    @Inject
    PartnerMapper partnerMapper;

    @Transactional
    public PageResponse<PartnerResponse> list(PartnerStatus status, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        PartnerStatus effective = status == null ? PartnerStatus.PENDING : status;
        PanacheQuery<Partner> query = partnerRepository.findByStatus(effective, safePage, safeSize);
        return new PageResponse<>(query.list().stream().map(partnerMapper::toResponse).toList(), safePage, safeSize,
                query.count());
    }

    @Transactional
    public PartnerDetailResponse detail(UUID partnerId) {
        return detailOf(find(partnerId));
    }

    @Audited
    @Transactional
    public PartnerDetailResponse update(UUID partnerId, PartnerProfileRequest request) {
        Partner partner = find(partnerId);
        try {
            partner.applyProfile(partnerMapper.toProfile(request));
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException(PartnerErrorCodes.PARTNER_INVALID_DATA, exception.getMessage());
        }
        return detailOf(partner);
    }

    @Audited
    @Transactional
    public PartnerDetailResponse approve(UUID partnerId, ApprovePartnerRequest request) {
        Partner partner = find(partnerId);
        if (partner.getStatus() != PartnerStatus.PENDING) {
            throw new InvalidStateException(PartnerErrorCodes.PARTNER_INVALID_STATE, "The partner is not pending");
        }
        try {
            partner.approve(Boolean.TRUE.equals(request.documentsVerified()), Boolean.TRUE.equals(request.protocolTrained()),
                    AuditSubject.current(), Instant.now());
        } catch (IllegalArgumentException exception) {
            throw new BusinessRuleException(PartnerErrorCodes.PARTNER_APPROVAL_INCOMPLETE,
                    "Documents and protocol training must be confirmed");
        }
        // The applicant becomes the first operator; the PARTNER role is still assigned in Keycloak.
        addOperatorIfMissing(partner.getId(), partner.getApplicantId());
        return detailOf(partner);
    }

    @Audited
    @Transactional
    public PartnerDetailResponse suspend(UUID partnerId, String reason) {
        Partner partner = find(partnerId);
        try {
            partner.suspend(reason);
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(PartnerErrorCodes.PARTNER_INVALID_STATE, exception.getMessage());
        }
        return detailOf(partner);
    }

    @Audited
    @Transactional
    public PartnerDetailResponse reactivate(UUID partnerId) {
        Partner partner = find(partnerId);
        try {
            partner.reactivate();
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(PartnerErrorCodes.PARTNER_INVALID_STATE, exception.getMessage());
        }
        return detailOf(partner);
    }

    @Audited
    @Transactional
    public PartnerDetailResponse addOperator(UUID partnerId, UUID userId) {
        Partner partner = find(partnerId);
        addOperatorIfMissing(partner.getId(), userId);
        try {
            partnerOperatorRepository.flush();
        } catch (PersistenceException exception) {
            if (UniqueViolations.isUniqueViolation(exception)) {
                throw new InvalidStateException(PartnerErrorCodes.PARTNER_OPERATOR_CONFLICT,
                        "The operator was added at the same time; reload and try again");
            }
            throw exception;
        }
        return detailOf(partner);
    }

    @Audited
    @Transactional
    public PartnerDetailResponse removeOperator(UUID partnerId, UUID userId) {
        Partner partner = find(partnerId);
        PartnerOperator operator = partnerOperatorRepository.findByPartnerAndUser(partnerId, userId)
                .orElseThrow(() -> new NotFoundException(PartnerErrorCodes.PARTNER_OPERATOR_NOT_FOUND, "Operator not found"));
        operator.deactivate();
        return detailOf(partner);
    }

    private void addOperatorIfMissing(UUID partnerId, UUID userId) {
        Optional<PartnerOperator> existing = partnerOperatorRepository.findByPartnerAndUser(partnerId, userId);
        if (existing.isPresent()) {
            existing.get().activate();
        } else {
            partnerOperatorRepository.persist(PartnerOperator.create(partnerId, userId));
        }
    }

    private PartnerDetailResponse detailOf(Partner partner) {
        return new PartnerDetailResponse(
                partnerMapper.toResponse(partner),
                partnerOperatorRepository.listByPartner(partner.getId()).stream().map(partnerMapper::toResponse).toList(),
                partnerMapper.toResponse(partnerQualityService.metrics(partner), settings.qualityWindowDays()));
    }

    private Partner find(UUID partnerId) {
        return partnerRepository.findByIdOptional(partnerId)
                .orElseThrow(() -> new NotFoundException(PartnerErrorCodes.PARTNER_NOT_FOUND, "Partner not found"));
    }
}
