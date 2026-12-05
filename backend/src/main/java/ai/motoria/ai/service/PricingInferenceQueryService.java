package ai.motoria.ai.service;

import ai.motoria.ai.domain.AiInference;
import ai.motoria.ai.domain.AiUseCase;
import ai.motoria.ai.dto.PricingViews;
import ai.motoria.ai.exception.AiErrorCodes;
import ai.motoria.ai.repository.AiInferenceRepository;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Backoffice audit of the fair prices and recommendations (add-comparador-precio, design D9): an analyst sees the
 * inputs, the version, the output and the explanation exactly as delivered. Only the two F3 use cases are served here.
 */
@ApplicationScoped
public class PricingInferenceQueryService {

    static final Set<AiUseCase> USE_CASES = Set.of(AiUseCase.PRICE_ESTIMATE, AiUseCase.BUYER_RECOMMENDATION);
    static final int MAX_PAGE_SIZE = 100;

    @Inject
    AiInferenceRepository aiInferenceRepository;

    @Inject
    PricingSettings settings;

    @Transactional
    public PageResponse<PricingViews.InferenceSummary> list(String useCase, UUID subjectRef, int page, int size) {
        AiUseCase parsed = parse(useCase);
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, MAX_PAGE_SIZE));
        PanacheQuery<AiInference> query = aiInferenceRepository.page(parsed, subjectRef, safePage, safeSize);
        List<PricingViews.InferenceSummary> items = query.list().stream()
                .map(PricingViewMapper::inferenceSummary)
                .toList();
        return new PageResponse<>(items, safePage, safeSize, query.count());
    }

    @Transactional
    public PricingViews.InferenceDetail detail(UUID id) {
        return aiInferenceRepository.findByIdOptional(id)
                .filter(inference -> USE_CASES.contains(inference.getUseCase()))
                .map(PricingViewMapper::inferenceDetail)
                .orElseThrow(() -> new NotFoundException(AiErrorCodes.AI_INFERENCE_NOT_FOUND,
                        "The inference does not exist"));
    }

    public PricingViews.Parameters parameters() {
        return new PricingViews.Parameters(settings.country(), settings.pricing(), settings.recommendation(),
                FairPriceModel.VERSION, ComparableRules.VERSION, RecommendationRules.VERSION);
    }

    static AiUseCase parse(String useCase) {
        if (useCase == null || useCase.isBlank()) {
            return AiUseCase.PRICE_ESTIMATE;
        }
        for (AiUseCase candidate : USE_CASES) {
            if (candidate.name().equals(useCase)) {
                return candidate;
            }
        }
        throw new InvalidRequestException(AiErrorCodes.PRICING_USE_CASE_INVALID,
                "Use PRICE_ESTIMATE or BUYER_RECOMMENDATION");
    }
}
