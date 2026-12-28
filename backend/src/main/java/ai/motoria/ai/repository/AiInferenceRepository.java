package ai.motoria.ai.repository;

import ai.motoria.ai.domain.AiInference;
import ai.motoria.ai.domain.AiUseCase;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.UUID;

@ApplicationScoped
public class AiInferenceRepository implements PanacheRepositoryBase<AiInference, UUID> {

    /**
     * Inferences of one use case, newest first (add-comparador-precio, backoffice audit). Served by
     * {@code ix_ai_inference_use_case} (V5); with a subject, by {@code ix_ai_inference_subject}.
     */
    public PanacheQuery<AiInference> page(AiUseCase useCase, UUID subjectRef, int page, int size) {
        Sort sort = Sort.descending("createdAt");
        if (subjectRef == null) {
            return find("useCase = :useCase", sort, Parameters.with("useCase", useCase)).page(page, size);
        }
        return find("useCase = :useCase and subjectRef = :subject", sort,
                Parameters.with("useCase", useCase).and("subject", subjectRef)).page(page, size);
    }
}
