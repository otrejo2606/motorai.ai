package ai.motoria.coverage.repository;

import ai.motoria.coverage.domain.InsuranceQuoteOption;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class InsuranceQuoteOptionRepository implements PanacheRepositoryBase<InsuranceQuoteOption, UUID> {

    public List<InsuranceQuoteOption> forQuote(UUID quoteId) {
        return list("quoteId", Sort.ascending("position"), quoteId);
    }

    public List<InsuranceQuoteOption> forQuotes(Collection<UUID> quoteIds) {
        return quoteIds.isEmpty() ? List.of() : list("quoteId in ?1", Sort.ascending("position"), quoteIds);
    }
}
