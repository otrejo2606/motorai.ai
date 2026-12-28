package ai.motoria.ai.service;

import ai.motoria.ai.domain.RunningCost;
import ai.motoria.ai.dto.PricingRequests;
import ai.motoria.ai.dto.PricingViews;
import ai.motoria.ai.exception.AiErrorCodes;
import ai.motoria.ai.repository.RunningCostRepository;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.persistence.AuditSubject;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Consumption and maintenance cost loaded by an ADMIN (add-comparador-precio, design D8). The comparator shows them only
 * when a row covers the brand, model and year; otherwise "sin dato". Rows are retired, never edited.
 */
@ApplicationScoped
public class RunningCostService {

    static final int MAX_PAGE_SIZE = 100;

    @Inject
    RunningCostRepository runningCostRepository;

    @Inject
    PricingSettings settings;

    @Transactional
    public PageResponse<PricingViews.RunningCostView> list(String country, boolean activeOnly, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, MAX_PAGE_SIZE));
        PanacheQuery<RunningCost> query = runningCostRepository.page(country(country), activeOnly, safePage, safeSize);
        List<PricingViews.RunningCostView> items = query.list().stream().map(PricingViewMapper::runningCost).toList();
        return new PageResponse<>(items, safePage, safeSize, query.count());
    }

    @Transactional
    public PricingViews.RunningCostView create(PricingRequests.CreateRunningCost request) {
        List<String> problems = new ArrayList<>();
        if (request.yearTo() < request.yearFrom()) {
            problems.add("yearRange");
        }
        if (request.kmPerLiter() == null && request.maintenancePerYear() == null) {
            problems.add("noData");
        }
        if (request.maintenancePerYear() != null && (request.currency() == null || request.currency().isBlank())) {
            problems.add("currency");
        }
        if (!problems.isEmpty()) {
            throw new InvalidRequestException(AiErrorCodes.RUNNING_COST_INVALID, "The running cost is not valid",
                    problems);
        }
        RunningCost cost = RunningCost.load(country(request.countryCode()), request.brand().trim(),
                request.model().trim(), request.yearFrom(), request.yearTo(), request.kmPerLiter(),
                request.maintenancePerYear(), request.maintenancePerYear() == null ? null : request.currency(),
                request.sourceName().trim(), request.sourceDate(), ReferencePriceService.blankToNull(request.notes()));
        runningCostRepository.persist(cost);
        return PricingViewMapper.runningCost(cost);
    }

    @Transactional
    public PricingViews.RunningCostView deactivate(UUID id) {
        RunningCost cost = runningCostRepository.findByIdOptional(id)
                .orElseThrow(() -> new NotFoundException(AiErrorCodes.RUNNING_COST_NOT_FOUND,
                        "The running cost does not exist"));
        cost.deactivate(AuditSubject.current(), Instant.now());
        return PricingViewMapper.runningCost(cost);
    }

    private String country(String requested) {
        return requested == null || requested.isBlank() ? settings.country() : requested;
    }
}
