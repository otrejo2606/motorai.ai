package ai.motoria.bluebook.service;

import ai.motoria.bluebook.domain.MarketSnapshot;
import ai.motoria.common.port.CurrencyConversionPort;
import ai.motoria.common.port.ListingBluebookPort.Observation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Fixtures of the price guide tests (add-bluebook). */
final class BluebookFixtures {

    static final BigDecimal RATE = new BigDecimal("500");

    private BluebookFixtures() {
    }

    static CurrencyConversionPort currency() {
        return new CurrencyConversionPort() {
            @Override
            public BigDecimal colonesPerDollar() {
                return RATE;
            }

            @Override
            public BigDecimal toColones(BigDecimal amount, String currency) {
                if (amount == null) {
                    return null;
                }
                return "CRC".equals(currency) ? amount : "USD".equals(currency) ? amount.multiply(RATE) : null;
            }
        };
    }

    static Observation tucson(int year, long price, String currency, Integer km) {
        return new Observation("HYUNDAI", "HYUNDAI.TUCSON", "Hyundai", "Tucson", year, "CAR",
                BigDecimal.valueOf(price), currency, km);
    }

    /** {@code count} Tucson of a year: 10.0, 10.2, 10.4... million colones and 90 000, 95 000... km. */
    static List<Observation> tucsons(int year, int count) {
        List<Observation> list = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            list.add(tucson(year, 10_000_000L + index * 200_000L, "CRC", 90_000 + index * 5_000));
        }
        return list;
    }

    static MarketSnapshot snapshot(LocalDate day, int year, int priced, long median, int sold, Long closing,
                                   boolean demo) {
        return new MarketSnapshot("CR", day, "HYUNDAI", "HYUNDAI.TUCSON", "Hyundai", "Tucson", year, "CAR", priced,
                priced, BigDecimal.valueOf(median), BigDecimal.valueOf(median), BigDecimal.valueOf(median - 900_000),
                BigDecimal.valueOf(median + 900_000), 110_000, 0, null, 90, sold,
                closing == null ? null : BigDecimal.valueOf(closing), sold == 0 ? null : 41, demo);
    }
}
