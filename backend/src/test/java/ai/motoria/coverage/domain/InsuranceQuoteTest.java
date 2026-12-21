package ai.motoria.coverage.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-respaldo-aliados D14: states of the online quote, minimum data and masked identification. */
class InsuranceQuoteTest {

    private static final Instant NOW = Instant.parse("2026-12-21T15:00:00Z");

    static InsuranceQuote quote() {
        return InsuranceQuote.create("MOT-C-ABCDE", UUID.randomUUID(), InsuranceQuoteAdapterKind.SIMULATOR,
                new InsuranceQuote.Source(RequestOrigin.LISTING, UUID.randomUUID(), null, "P:BKL482"),
                new InsuranceQuote.Vehicle("BKL482", "Toyota", "Corolla", 2019, InsuredVehicleType.CAR,
                        VehicleUse.PRIVATE, new BigDecimal("9500000"), "CRC"),
                new InsuranceQuote.Holder("Ana Mora", HolderIdType.CEDULA, "102340567", LocalDate.of(1990, 5, 4),
                        CostaRicaProvince.SAN_JOSE, "+50688887777", "ana@demo.cr"),
                EnumSet.of(InsuranceCoverage.CIVIL_LIABILITY, InsuranceCoverage.OWN_DAMAGE),
                DeductiblePreference.MEDIUM, "2026-12-COT", NOW);
    }

    static InsuranceQuoteOption option(InsuranceQuote quote, Instant validUntil) {
        return InsuranceQuoteOption.create(quote.getId(), 0, new InsuranceQuoteOption.Data("Aseguradora Demo A (ficticia)",
                null, new BigDecimal("400000"), new BigDecimal("35000"), "CRC",
                EnumSet.of(InsuranceCoverage.CIVIL_LIABILITY), "15 %", null, validUntil, null));
    }

    @Test
    void aQuoteStartsQuotingAndMovesToQuotedThenChosen() {
        InsuranceQuote quote = quote();
        assertEquals(InsuranceQuoteStatus.QUOTING, quote.getStatus());
        InsuranceQuoteOption option = option(quote, NOW.plus(Duration.ofDays(15)));
        quote.quoted(List.of(option), "SIM-1", NOW);
        assertEquals(InsuranceQuoteStatus.QUOTED, quote.getStatus());
        assertEquals(NOW.plus(Duration.ofDays(15)), quote.getValidUntil());
        quote.choose(option, NOW.plus(Duration.ofDays(1)));
        assertEquals(InsuranceQuoteStatus.CHOSEN, quote.getStatus());
        assertEquals(option.getId(), quote.getChosenOptionId());
        assertThrows(IllegalStateException.class, () -> quote.expire(NOW));
    }

    @Test
    void aQuoteWithoutOptionsCannotBeChosen() {
        InsuranceQuote quote = quote();
        InsuranceQuoteOption option = option(quote, NOW.plus(Duration.ofDays(15)));
        assertThrows(IllegalStateException.class, () -> quote.choose(option, NOW));
        assertThrows(IllegalArgumentException.class, () -> quote.quoted(List.of(), null, NOW));
    }

    @Test
    void aLapsedOptionCannotBeChosen() {
        InsuranceQuote quote = quote();
        InsuranceQuoteOption option = option(quote, NOW.plus(Duration.ofDays(1)));
        quote.quoted(List.of(option), null, NOW);
        assertThrows(IllegalStateException.class, () -> quote.choose(option, NOW.plus(Duration.ofDays(2))));
    }

    @Test
    void expiringOrFailingReducesThePersonalData() {
        InsuranceQuote expired = quote();
        expired.expire(NOW);
        assertEquals(InsuranceQuoteStatus.EXPIRED, expired.getStatus());
        assertEquals("*****0567", expired.getHolderIdNumber());
        assertNull(expired.getHolderBirthDate());
        assertEquals(NOW, expired.getDataReducedAt());

        InsuranceQuote failed = quote();
        failed.fail(null, NOW);
        assertEquals(InsuranceQuoteStatus.FAILED, failed.getStatus());
        assertEquals("No se pudo cotizar", failed.getFailureReason());
        assertEquals("*****0567", failed.maskedHolderId());
    }

    @Test
    void dueWhenTheOptionsLapseOrNobodyAnswers() {
        InsuranceQuote quoting = quote();
        assertFalse(quoting.isDue(NOW.plus(Duration.ofHours(71)), Duration.ofHours(72)));
        assertTrue(quoting.isDue(NOW.plus(Duration.ofHours(72)), Duration.ofHours(72)));

        InsuranceQuote quoted = quote();
        quoted.quoted(List.of(option(quoted, NOW.plus(Duration.ofDays(15)))), null, NOW);
        assertFalse(quoted.isDue(NOW.plus(Duration.ofDays(14)), Duration.ofHours(72)));
        assertTrue(quoted.isDue(NOW.plus(Duration.ofDays(15)), Duration.ofHours(72)));
    }

    @Test
    void identificationFollowsCostaRicanFormatsAndIsMasked() {
        assertEquals("102340567", HolderIdType.CEDULA.normalize("1-0234-0567"));
        assertNull(HolderIdType.CEDULA.normalize("012345678"));
        assertNull(HolderIdType.CEDULA.normalize("12345"));
        assertEquals("155812345678", HolderIdType.DIMEX.normalize("155812345678"));
        assertNull(HolderIdType.DIMEX.normalize("1558123"));
        assertEquals("********5678", HolderIdType.mask("155812345678"));
    }

    @Test
    void anOptionNeedsPositivePremiumsAndValidity() {
        InsuranceQuote quote = quote();
        assertThrows(IllegalArgumentException.class, () -> InsuranceQuoteOption.create(quote.getId(), 0,
                new InsuranceQuoteOption.Data("X", null, BigDecimal.ZERO, BigDecimal.ONE, "CRC",
                        EnumSet.of(InsuranceCoverage.THEFT), "10 %", null, NOW, null)));
        assertThrows(IllegalArgumentException.class, () -> InsuranceQuoteOption.create(quote.getId(), 0,
                new InsuranceQuoteOption.Data("X", null, BigDecimal.ONE, BigDecimal.ONE, "EUR",
                        EnumSet.of(InsuranceCoverage.THEFT), "10 %", null, NOW, null)));
        assertThrows(IllegalArgumentException.class, () -> InsuranceQuoteOption.create(quote.getId(), 0,
                new InsuranceQuoteOption.Data("X", null, BigDecimal.ONE, BigDecimal.ONE, "CRC",
                        EnumSet.of(InsuranceCoverage.THEFT), "10 %", null, null, null)));
    }

    @Test
    void quoteCodesHaveTheirOwnPrefix() {
        assertTrue(CoverageCodes.QUOTE.matcher(CoverageCodes.nextQuote()).matches());
        assertFalse(CoverageCodes.REQUEST.matcher(CoverageCodes.nextQuote()).matches());
    }

    @Test
    void adapterNamesParseAndOffIsEmpty() {
        assertEquals(InsuranceQuoteAdapterKind.BROKERNEXUS, InsuranceQuoteAdapterKind.parse("brokernexus").orElseThrow());
        assertEquals(InsuranceQuoteAdapterKind.BROKERNEXUS, InsuranceQuoteAdapterKind.parse("broker-nexus").orElseThrow());
        assertEquals(InsuranceQuoteAdapterKind.SIMULATOR, InsuranceQuoteAdapterKind.parse(" simulator ").orElseThrow());
        assertTrue(InsuranceQuoteAdapterKind.parse("off").isEmpty());
        assertTrue(InsuranceQuoteAdapterKind.parse("").isEmpty());
    }
}
