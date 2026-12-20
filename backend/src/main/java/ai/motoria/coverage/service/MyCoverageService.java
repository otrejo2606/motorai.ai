package ai.motoria.coverage.service;

import ai.motoria.coverage.domain.Contract;
import ai.motoria.coverage.domain.Partner;
import ai.motoria.coverage.domain.PartnerRequest;
import ai.motoria.coverage.dto.CoverageViews;
import ai.motoria.coverage.repository.ContractRepository;
import ai.motoria.coverage.repository.PartnerRepository;
import ai.motoria.coverage.repository.PartnerRequestRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** «Mis respaldos» (design D9): each product with its own status, the policies and warranties, and the claims. */
@ApplicationScoped
public class MyCoverageService {

    @Inject
    PartnerRequestService requestService;

    @Inject
    ClaimService claimService;

    @Inject
    ContractRepository contracts;

    @Inject
    PartnerRepository partners;

    @Inject
    PartnerRequestRepository requests;

    @Transactional
    public CoverageViews.MyCoverage mine(UUID buyerId) {
        List<CoverageViews.RequestView> requestViews = requestService.mine(buyerId);
        List<Contract> list = contracts.forHolder(buyerId);
        Instant now = Instant.now();
        Map<UUID, Partner> partnerById = list.isEmpty() ? Map.of() : partners.listAll().stream()
                .collect(Collectors.toMap(Partner::getId, Function.identity()));
        List<UUID> requestIds = list.stream().map(Contract::getRequestId).filter(java.util.Objects::nonNull).toList();
        Map<UUID, String> codes = requestIds.isEmpty() ? Map.of() : requests.list("id in ?1", requestIds).stream()
                .collect(Collectors.toMap(PartnerRequest::getId, PartnerRequest::getCode));
        List<CoverageViews.ContractView> contractViews = list.stream()
                .map(contract -> CoverageViewMapper.contract(contract,
                        contract.getPartnerId() == null ? null : partnerById.get(contract.getPartnerId()),
                        contract.getRequestId() == null ? null : codes.get(contract.getRequestId()), now))
                .toList();
        return new CoverageViews.MyCoverage(requestViews, contractViews, claimService.mine(buyerId));
    }
}
