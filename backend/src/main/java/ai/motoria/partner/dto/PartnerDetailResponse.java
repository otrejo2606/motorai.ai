package ai.motoria.partner.dto;

import java.util.List;

/**
 * Administrator view: partner, operators and quality metrics of the configured window.
 */
public record PartnerDetailResponse(
        PartnerResponse partner,
        List<OperatorResponse> operators,
        PartnerMetricsResponse metrics) {
}
