package ai.motoria.financing.repository;

import ai.motoria.financing.domain.ReferenceRate;
import ai.motoria.financing.domain.ReferenceRateCode;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;

@ApplicationScoped
public class ReferenceRateRepository implements PanacheRepositoryBase<ReferenceRate, ReferenceRateCode> {

    public List<ReferenceRate> all() {
        return listAll(Sort.ascending("code"));
    }
}
