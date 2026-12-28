package ai.motoria.financing.repository;

import ai.motoria.financing.domain.CreditApplication;
import ai.motoria.financing.domain.CreditApplicationStatus;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Page;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class CreditApplicationRepository implements PanacheRepositoryBase<CreditApplication, UUID> {

    private static final EnumSet<CreditApplicationStatus> OPEN = EnumSet.of(CreditApplicationStatus.SENT,
            CreditApplicationStatus.IN_REVIEW, CreditApplicationStatus.PREAPPROVED);

    public List<CreditApplication> forBuyer(UUID buyerId) {
        return list("buyerId", Sort.descending("createdAt"), buyerId);
    }

    public boolean openExists(UUID buyerId, UUID listingId, UUID bankId) {
        return count("buyerId = ?1 and listingId = ?2 and bankId = ?3 and status in ?4", buyerId, listingId, bankId,
                OPEN) > 0;
    }

    /** Another request of the same buyer for the same car to the same bank sent since this moment (D9 duplicate). */
    public boolean sentSince(UUID buyerId, UUID listingId, UUID bankId, java.time.Instant since) {
        return count("buyerId = ?1 and listingId = ?2 and bankId = ?3 and createdAt >= ?4", buyerId, listingId, bankId,
                since) > 0;
    }

    public boolean codeTaken(String code) {
        return count("motCode", code) > 0;
    }

    /** Loans the bank reported with insurance included, for this buyer (D14). */
    public List<CreditApplication> withIncludedInsurance(UUID buyerId) {
        return list("buyerId = ?1 and includesInsurance = true", Sort.descending("createdAt"), buyerId);
    }

    public long countSentSince(UUID buyerId, java.time.Instant since) {
        return count("buyerId = ?1 and createdAt >= ?2", buyerId, since);
    }

    public List<CreditApplication> forBank(UUID bankId, CreditApplicationStatus status, int page, int size) {
        Sort sort = Sort.descending("createdAt");
        return (status == null ? find("bankId", sort, bankId) : find("bankId = ?1 and status = ?2", sort, bankId, status))
                .page(Page.of(page, size)).list();
    }

    public long countForBank(UUID bankId, CreditApplicationStatus status) {
        return status == null ? count("bankId", bankId) : count("bankId = ?1 and status = ?2", bankId, status);
    }

    public List<CreditApplication> all(CreditApplicationStatus status, int page, int size) {
        Sort sort = Sort.descending("createdAt");
        return (status == null ? findAll(sort) : find("status", sort, status)).page(Page.of(page, size)).list();
    }

    public long countAll(CreditApplicationStatus status) {
        return status == null ? count() : count("status", status);
    }
}
