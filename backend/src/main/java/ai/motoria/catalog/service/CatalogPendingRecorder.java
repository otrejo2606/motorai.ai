package ai.motoria.catalog.service;

import ai.motoria.catalog.domain.CatalogEnums;
import ai.motoria.catalog.domain.CatalogPending;
import ai.motoria.catalog.domain.CatalogPendingListing;
import ai.motoria.catalog.repository.CatalogPendingListingRepository;
import ai.motoria.catalog.repository.CatalogPendingRepository;
import io.quarkus.logging.Log;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.UUID;

/**
 * Records a name that did not match the catalog and the listing that carries it (design D5). It runs in its own short
 * transaction and swallows every failure (for example two listings that record the same new name at the same time and
 * hit {@code ux_catalog_pending_level_code}): a pending name is a hint for the ADMIN and must never block nor roll back
 * the save of a listing. The next save or the matching job records it again.
 */
@ApplicationScoped
public class CatalogPendingRecorder {

    @Inject
    CatalogPendingRepository pendingRepository;

    @Inject
    CatalogPendingListingRepository usageRepository;

    /** Most new names a seller can open from one listing; above it the text stays on the listing only (OWASP A04). */
    @ConfigProperty(name = "motoria.catalog.pending.max-seller-names-per-listing", defaultValue = "5")
    int maxSellerNamesPerListing;

    public void record(CatalogEnums.PendingLevel level, String proposedCode, String parentCode, String rawText,
                       Integer modelYear, CatalogEnums.PendingOrigin origin, String suggestedCode, UUID listingId) {
        try {
            QuarkusTransaction.requiringNew().run(() -> recordInTransaction(level, proposedCode, parentCode, rawText,
                    modelYear, origin, suggestedCode, listingId));
        } catch (RuntimeException exception) {
            Log.warnv("Catalog pending name not recorded | level={0} code={1} listing={2} error={3}", level,
                    proposedCode, listingId, exception.getClass().getSimpleName());
        }
    }

    void recordInTransaction(CatalogEnums.PendingLevel level, String proposedCode, String parentCode, String rawText,
                             Integer modelYear, CatalogEnums.PendingOrigin origin, String suggestedCode,
                             UUID listingId) {
        CatalogPending pending = pendingRepository.findByCode(level, proposedCode).orElse(null);
        if (pending == null) {
            if (origin == CatalogEnums.PendingOrigin.SELLER && listingId != null
                    && usageRepository.countOpenSellerNames(listingId) >= maxSellerNamesPerListing) {
                Log.warnv("Catalog pending name limit reached | level={0} listing={1}", level, listingId);
                return;
            }
            pending = CatalogPending.open(level, proposedCode, parentCode, rawText, modelYear, origin, suggestedCode);
            pendingRepository.persist(pending);
        }
        if (listingId != null && !usageRepository.exists(pending.getId(), listingId)) {
            usageRepository.persist(CatalogPendingListing.of(pending.getId(), listingId));
        }
    }
}
