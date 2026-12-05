package ai.motoria.ai.service;

import ai.motoria.ai.domain.ConfidenceLevel;
import ai.motoria.ai.domain.PriceEstimateStatus;
import ai.motoria.ai.domain.PricePosition;
import ai.motoria.common.port.MarketListing;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Builders of market listings and estimates for the tests of add-comparador-precio.
 */
final class PricingFixtures {

    private PricingFixtures() {
    }

    static Builder listing() {
        return new Builder();
    }

    static FairPriceEstimate estimate(PricePosition position, ConfidenceLevel level) {
        return new FairPriceEstimate(PriceEstimateStatus.ESTIMATED, "CRC", new BigDecimal("10000000"),
                new BigDecimal("9000000"), new BigDecimal("10000000"), new BigDecimal("11000000"),
                new BigDecimal("0.80"), level, position, BigDecimal.ZERO, 10, 0, 0, BigDecimal.ZERO, List.of(),
                List.of(), List.of());
    }

    static final class Builder {

        private UUID id = UUID.randomUUID();
        private String status = MarketListing.PUBLISHED;
        private String brand = "Toyota";
        private String model = "RAV4";
        private Integer year = 2020;
        private Integer mileage = 60000;
        private BigDecimal price = new BigDecimal("15000000");
        private String currency = "CRC";
        private String bodyType = "SUV";
        private String fuel = "GASOLINE";
        private Integer seats = 5;
        private String trustLevel = "SELF_DECLARED";
        private List<String> features = List.of();
        private String certificationLevel;
        private int certificationRank;
        private UUID inspectionId;
        private boolean sponsored;

        Builder id(UUID value) {
            id = value;
            return this;
        }

        Builder status(String value) {
            status = value;
            return this;
        }

        Builder brand(String value) {
            brand = value;
            return this;
        }

        Builder model(String value) {
            model = value;
            return this;
        }

        Builder year(Integer value) {
            year = value;
            return this;
        }

        Builder mileage(Integer value) {
            mileage = value;
            return this;
        }

        Builder price(String value) {
            price = value == null ? null : new BigDecimal(value);
            return this;
        }

        Builder currency(String value) {
            currency = value;
            return this;
        }

        Builder bodyType(String value) {
            bodyType = value;
            return this;
        }

        Builder fuel(String value) {
            fuel = value;
            return this;
        }

        Builder seats(Integer value) {
            seats = value;
            return this;
        }

        Builder trustLevel(String value) {
            trustLevel = value;
            return this;
        }

        Builder features(List<String> value) {
            features = value;
            return this;
        }

        Builder certified(String level, int rank, UUID inspection) {
            certificationLevel = level;
            certificationRank = rank;
            inspectionId = inspection;
            return this;
        }

        Builder sponsored(boolean value) {
            sponsored = value;
            return this;
        }

        MarketListing build() {
            return new MarketListing(id, status, "CR", "CAR", brand + " " + model, brand, model, year, mileage, price,
                    currency, bodyType, fuel, "AUTOMATIC", "FWD", "PRIVATE", "SAN_JOSE", 5, seats, 2000, "AGENCY",
                    "GOOD", Boolean.TRUE, Boolean.TRUE, false, trustLevel, features, certificationLevel,
                    certificationRank, inspectionId, sponsored, null, Instant.parse("2026-11-01T00:00:00Z"),
                    Instant.parse("2026-11-01T00:00:00Z"));
        }
    }
}
