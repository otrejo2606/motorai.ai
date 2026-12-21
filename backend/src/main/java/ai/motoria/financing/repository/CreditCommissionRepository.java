package ai.motoria.financing.repository;

import ai.motoria.financing.domain.CommissionKind;
import ai.motoria.financing.domain.CreditCommission;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class CreditCommissionRepository implements PanacheRepositoryBase<CreditCommission, UUID> {

    public List<CreditCommission> forApplication(UUID applicationId) {
        return list("applicationId", Sort.ascending("accruedAt"), applicationId);
    }

    public boolean exists(UUID applicationId, CommissionKind kind) {
        return count("applicationId = ?1 and kind = ?2", applicationId, kind) > 0;
    }

    /** What was already accrued for the request: the advance a disbursement fee discounts. */
    public BigDecimal accruedFor(UUID applicationId) {
        return forApplication(applicationId).stream().map(CreditCommission::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Banks with commissions not yet in a settlement accrued before this moment. */
    public List<UUID> banksWithUnsettled(Instant before) {
        return getEntityManager().createQuery("select distinct c.bankId from CreditCommission c "
                        + "where c.settlementId is null and c.accruedAt < :before", UUID.class)
                .setParameter("before", before).getResultList();
    }

    public List<CreditCommission> unsettled(UUID bankId, Instant before) {
        return list("bankId = ?1 and settlementId is null and accruedAt < ?2", Sort.ascending("accruedAt"), bankId,
                before);
    }

    public List<CreditCommission> forSettlement(UUID settlementId) {
        return list("settlementId", Sort.ascending("accruedAt"), settlementId);
    }
}
