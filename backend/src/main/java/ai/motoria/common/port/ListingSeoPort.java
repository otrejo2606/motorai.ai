package ai.motoria.common.port;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Implemented by {@code listing} for the pages that search engines read (add-seo-portal): only published listings and
 * only the data the portal already shows to anyone. Never the plate, the VIN nor data of the seller.
 */
public interface ListingSeoPort {

    /** The listing while it is published; empty otherwise. */
    Optional<SeoListing> published(UUID listingId);

    /**
     * Published listings, newest first.
     *
     * @param makeKey     catalog make code in upper case (TOYOTA), null for every make
     * @param modelKey    catalog model code in upper case (TOYOTA.HILUX), null for every model
     * @param province    province code (SAN_JOSE), null for every province
     */
    List<SeoListing> publishedList(String makeKey, String modelKey, String province, int limit);

    /**
     * Published listings of some vehicle categories, newest first (add-motos-cuadraciclos: /motos and /cuadraciclos).
     *
     * @param categories listing category codes (MOTORCYCLE, ATV, RV)
     */
    List<SeoListing> publishedInCategories(List<String> categories, int limit);

    /** Published listings per make and model, for the landing pages and the sitemap. */
    List<SeoModelCount> modelCounts();

    /** Published listings per province code. */
    List<SeoProvinceCount> provinceCounts();

    /** Published listings for the sitemap: id and last change, newest first. */
    List<SeoSitemapEntry> sitemapEntries(int limit);

    /**
     * @param province       province code, null when not declared
     * @param transmission   transmission code, null when not declared
     * @param fuel           fuel code, null when not declared
     * @param certification  certificate code only while it is valid, null otherwise
     * @param makeKey        catalog make code, or the slug of the brand
     * @param modelKey       catalog model code, or make and slug of the model
     * @param photoUrls      public photos, cover first
     */
    record SeoListing(UUID id, String title, String description, String brand, String model, String makeKey,
                      String modelKey, Integer modelYear, Integer mileage, BigDecimal price, String currency,
                      String province, String transmission, String fuel, String certification, Instant updatedAt,
                      List<String> photoUrls) {
    }

    /**
     * @param brand  brand as sellers wrote it (most frequent spelling)
     * @param model  model as sellers wrote it (most frequent spelling)
     */
    record SeoModelCount(String makeKey, String modelKey, String brand, String model, long listings) {
    }

    record SeoProvinceCount(String province, long listings) {
    }

    record SeoSitemapEntry(UUID id, Instant updatedAt) {
    }
}
