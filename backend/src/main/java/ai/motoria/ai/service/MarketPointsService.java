package ai.motoria.ai.service;

import ai.motoria.ai.dto.PricingViews;
import ai.motoria.ai.exception.AiErrorCodes;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.CurrencyConversionPort;
import ai.motoria.common.port.ListingMarketPort;
import ai.motoria.common.port.MarketListing;
import ai.motoria.common.port.MarketQuery;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * «Comparación de precios» of a published listing (add-informe-vehiculo, design D9): the published listings of the same
 * make and model and close years as ANONYMOUS points (price, model year, mileage) for the scatter charts «Por año» and
 * «Por kilometraje». No listing id, plate, seller nor place ever leaves; the points are sorted by price so their order
 * says nothing either. Prices are normalized to colones with the exchange rate in force (add-tipo-cambio-bccr) and the
 * answer says how many were converted and at which rate. Only Motoria's own listings. Below the minimum sample nothing
 * is drawn: the answer says INSUFFICIENT_DATA and how many there were. Not an estimate, so nothing is recorded in
 * ai_inference.
 */
@ApplicationScoped
public class MarketPointsService {

    static final String CRC = "CRC";
    static final String STATUS_OK = "OK";
    static final String STATUS_INSUFFICIENT = "INSUFFICIENT_DATA";

    @Inject
    ListingMarketPort listingMarketPort;

    @Inject
    CurrencyConversionPort currencyConversionPort;

    @ConfigProperty(name = "motoria.pricing.market-points.min-sample", defaultValue = "5")
    int minSample = 5;

    @ConfigProperty(name = "motoria.pricing.market-points.max-points", defaultValue = "150")
    int maxPoints = 150;

    @ConfigProperty(name = "motoria.pricing.market-points.year-window", defaultValue = "3")
    int yearWindow = 3;

    /**
     * @throws NotFoundException PRICING_LISTING_NOT_FOUND when the listing does not exist or is not published
     */
    @Transactional
    public PricingViews.MarketPoints points(UUID listingId) {
        MarketListing subject = listingMarketPort.findListing(listingId)
                .filter(MarketListing::isPublished)
                .orElseThrow(() -> new NotFoundException(AiErrorCodes.PRICING_LISTING_NOT_FOUND,
                        "The listing does not exist or is not published"));
        Integer year = subject.modelYear();
        int window = Math.max(0, yearWindow);
        Integer yearFrom = year == null ? null : year - window;
        Integer yearTo = year == null ? null : year + window;
        int limit = Math.max(1, Math.min(maxPoints, 500));
        List<MarketListing> comparables = subject.brand() == null || subject.model() == null ? List.of()
                : listingMarketPort.search(new MarketQuery(subject.countryCode(), null, subject.id(), subject.brand(),
                        subject.model(), null, List.of(), List.of(), List.of(), null, null, yearFrom, yearTo, null,
                        null, null, false, limit, subject.catalogModelCode()));

        BigDecimal rate = null;
        int converted = 0;
        List<PricingViews.MarketPoint> points = new ArrayList<>();
        for (MarketListing comparable : comparables) {
            if (points.size() == limit || comparable.id().equals(subject.id())) {
                continue;
            }
            BigDecimal colones = colones(comparable.price(), comparable.currency());
            if (colones == null) {
                continue;
            }
            boolean wasConverted = !CRC.equals(comparable.currency());
            if (wasConverted) {
                converted++;
            }
            points.add(new PricingViews.MarketPoint(colones, comparable.modelYear(), comparable.mileage(),
                    wasConverted));
        }
        points.sort(Comparator.comparing(PricingViews.MarketPoint::price));

        BigDecimal subjectColones = colones(subject.price(), subject.currency());
        boolean subjectConverted = subjectColones != null && !CRC.equals(subject.currency());
        if (converted > 0 || subjectConverted) {
            rate = currencyConversionPort.colonesPerDollar();
        }
        boolean enough = points.size() >= Math.max(1, minSample) && subjectColones != null;
        return new PricingViews.MarketPoints(enough ? STATUS_OK : STATUS_INSUFFICIENT, CRC, subject.brand(),
                subject.model(), yearFrom, yearTo, points.size(), Math.max(1, minSample), converted, rate,
                subjectColones == null ? null : new PricingViews.MarketPoint(subjectColones, subject.modelYear(),
                        subject.mileage(), subjectConverted),
                enough ? List.copyOf(points) : List.of());
    }

    private BigDecimal colones(BigDecimal price, String currency) {
        if (price == null || price.signum() <= 0 || currency == null) {
            return null;
        }
        BigDecimal colones = CRC.equals(currency) ? price : currencyConversionPort.toColones(price, currency);
        return colones == null || colones.signum() <= 0 ? null : colones.setScale(0, RoundingMode.HALF_UP);
    }
}
