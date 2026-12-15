package ai.motoria.financing.repository;

import ai.motoria.financing.domain.LoanProduct;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class LoanProductRepository implements PanacheRepositoryBase<LoanProduct, UUID> {

    public List<LoanProduct> forBank(UUID bankId) {
        return list("bankId", Sort.ascending("name"), bankId);
    }

    /** Active products of active banks: what a buyer can simulate with. */
    public List<LoanProduct> offered() {
        return getEntityManager().createQuery("""
                        select p from LoanProduct p, Bank b
                        where b.id = p.bankId and p.active = true and b.active = true
                        order by p.annualRate, p.name""", LoanProduct.class)
                .getResultList();
    }
}
