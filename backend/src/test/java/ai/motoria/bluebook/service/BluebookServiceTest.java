package ai.motoria.bluebook.service;

import ai.motoria.bluebook.domain.MarketSnapshot;
import ai.motoria.bluebook.dto.BluebookViews;
import ai.motoria.bluebook.exception.BluebookErrorCodes;
import ai.motoria.bluebook.repository.MarketSnapshotRepository;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.port.BluebookSeoPort;
import ai.motoria.common.port.ListingBluebookPort;
import ai.motoria.common.port.ListingBluebookPort.Observation;
import ai.motoria.common.port.ReferencePricePort;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-bluebook: the public guide gives aggregates in colones, nothing below the minimum sample, the trend against the
 * snapshots of 30 and 90 days ago, and never anything that identifies a listing.
 */
class BluebookServiceTest {

    private final ListingBluebookPort listings = mock(ListingBluebookPort.class);
    private final ReferencePricePort references = mock(ReferencePricePort.class);
    private final MarketSnapshotRepository repository = mock(MarketSnapshotRepository.class);
    private BluebookService service;
    private LocalDate today;

    @BeforeEach
    void setUp() {
        service = new BluebookService();
        service.listings = listings;
        service.referencePrices = references;
        service.repository = repository;
        service.currencyConversionPort = BluebookFixtures.currency();
        service.settings = new BluebookSettings();
        today = service.settings.today();
        when(references.inForce(any(), any(), any(), any(), anyInt(), any())).thenReturn(List.of());
        when(repository.series(any(), any(), any(), anyInt(), any(), any(), any())).thenReturn(List.of());
    }

    private void published(List<Observation> observations) {
        when(listings.published("CR", "HYUNDAI", "HYUNDAI.TUCSON")).thenReturn(observations);
    }

    @Test
    void theFiguresOfAYearComeInRoundedColones() {
        List<Observation> observations = new ArrayList<>(BluebookFixtures.tucsons(2019, 6));
        observations.add(BluebookFixtures.tucson(2019, 23_457, "USD", 98_400));
        observations.addAll(BluebookFixtures.tucsons(2017, 2));
        published(observations);

        BluebookViews.Guide guide = service.guide("hyundai", "tucson", 2019);

        assertEquals("OK", guide.status());
        assertEquals("HYUNDAI", guide.make());
        assertEquals("HYUNDAI.TUCSON", guide.model());
        assertEquals("Hyundai", guide.brand());
        assertEquals("Tucson", guide.modelName());
        assertEquals(2019, guide.year());
        assertEquals("CAR", guide.category());
        assertEquals("CRC", guide.currency());
        assertEquals("MOTORIA_LISTINGS", guide.source());
        assertEquals("LOW", guide.sampleLevel());
        assertEquals(7, guide.listings());
        // 10.0 to 11.0 million every 200 000, plus USD 23 457 x 500 = 11 728 500.
        BluebookViews.Figures figures = guide.figures();
        assertEquals(7, figures.listings());
        assertEquals(new BigDecimal("10600000"), figures.median());
        assertEquals(new BigDecimal("10676000"), figures.average());
        assertEquals(new BigDecimal("10120000"), figures.low());
        assertEquals(new BigDecimal("11291000"), figures.high());
        assertEquals(1, figures.converted());
        assertEquals(BluebookFixtures.RATE, figures.exchangeRate());
        assertEquals(0, figures.excluded());
        assertEquals(new BluebookViews.Mileage(100_000, 97_000, 108_000), guide.mileage());
        assertEquals(List.of(new BluebookViews.YearCount(2019, 7, true), new BluebookViews.YearCount(2017, 2, false)),
                guide.years());

        // Scatter: the year asked for and the years around it, rounded, sorted by price, without a subject.
        BluebookViews.Points points = guide.points();
        assertEquals("OK", points.status());
        assertEquals(2016, points.yearFrom());
        assertEquals(2022, points.yearTo());
        assertEquals(9, points.count());
        assertEquals(1, points.converted());
        assertNull(points.subject());
        assertEquals(new BigDecimal("11729000"), points.points().get(8).price());
        assertEquals(98_000, points.points().get(8).mileage());
        assertTrue(points.points().get(8).converted());
    }

    @Test
    void belowTheMinimumSampleThereIsNoFigure() {
        published(BluebookFixtures.tucsons(2019, 4));

        BluebookViews.Guide guide = service.guide("HYUNDAI", "HYUNDAI.TUCSON", 2019);

        assertEquals("INSUFFICIENT_DATA", guide.status());
        assertEquals(4, guide.listings());
        assertEquals(5, guide.minSample());
        assertNull(guide.figures());
        assertNull(guide.mileage());
        assertNull(guide.trend());
        assertNull(guide.sales());
        assertNull(guide.sampleLevel());
        assertNull(guide.source());
        assertEquals("INSUFFICIENT_DATA", guide.points().status());
        assertTrue(guide.points().points().isEmpty());
        assertEquals(List.of(new BluebookViews.YearCount(2019, 4, false)), guide.years());
        verify(repository, never()).series(any(), any(), any(), anyInt(), any(), any(), any());
    }

    @Test
    void theMinimumSampleIsConfigurable() {
        published(BluebookFixtures.tucsons(2019, 4));
        service.settings.minSample = 4;
        assertEquals("OK", service.guide("hyundai", "tucson", 2019).status());
        service.settings.minSample = 8;
        published(BluebookFixtures.tucsons(2019, 7));
        assertEquals("INSUFFICIENT_DATA", service.guide("hyundai", "tucson", 2019).status());
    }

    @Test
    void aModelWithoutListingsSaysSoAndNothingElse() {
        published(List.of());

        BluebookViews.Guide guide = service.guide("hyundai", "tucson", null);

        assertEquals("INSUFFICIENT_DATA", guide.status());
        assertEquals(0, guide.listings());
        assertNull(guide.brand());
        assertNull(guide.category());
        assertTrue(guide.years().isEmpty());
        assertNull(guide.reference());
    }

    @Test
    void withoutEnoughListingsTheReferencePricesAreOneAggregateWithoutTheNameOfTheirSource() {
        published(BluebookFixtures.tucsons(2019, 2));
        when(references.inForce(eq("CR"), eq("HYUNDAI.TUCSON"), eq("Hyundai"), eq("Tucson"), eq(2019), any()))
                .thenReturn(List.of(
                        new ReferencePricePort.Reference(new BigDecimal("11400000"), "CRC", "Guía interna 2026",
                                LocalDate.of(2026, 10, 1)),
                        new ReferencePricePort.Reference(new BigDecimal("24000"), "USD", "Guía interna 2026",
                                LocalDate.of(2026, 11, 1)),
                        new ReferencePricePort.Reference(new BigDecimal("10900000"), "CRC", "Aliado A",
                                LocalDate.of(2026, 9, 15))));

        BluebookViews.Guide guide = service.guide("hyundai", "tucson", 2019);

        assertEquals("REFERENCE_ONLY", guide.status());
        assertEquals("REFERENCE_PRICES", guide.source());
        assertNull(guide.figures());
        assertTrue(guide.points().points().isEmpty());
// Un solo agregado, con la fecha más reciente y sin el nombre de ninguna fuente.
        assertEquals(new BluebookViews.ReferenceSummary(LocalDate.of(2026, 11, 1), 3, new BigDecimal("11433000"),
                new BigDecimal("10900000"), new BigDecimal("12000000")), guide.reference());
        assertTrue(java.util.Arrays.stream(BluebookViews.ReferenceSummary.class.getRecordComponents())
                .noneMatch(component -> component.getName().toLowerCase().contains("source")));
    }

    @Test
    void referencePricesOfAModelWithoutListingsAreLookedUpByItsKeys() {
        published(List.of());
        service.guide("land-rover", "range-rover-sport", 2018);
        verify(references).inForce(eq("CR"), eq("LAND-ROVER.RANGE-ROVER-SPORT"), eq("LAND ROVER"),
                eq("RANGE ROVER SPORT"), eq(2018), eq(today));
    }

    @Test
    void theTrendComparesWithTheSnapshotsOf30And90DaysAgo() {
        published(BluebookFixtures.tucsons(2019, 6));
        List<MarketSnapshot> history = List.of(
                BluebookFixtures.snapshot(today.minusDays(120), 2019, 8, 11_200_000, 0, null, false),
                // 93 days ago: inside the tolerance of "90 days ago".
                BluebookFixtures.snapshot(today.minusDays(93), 2019, 8, 11_000_000, 0, null, false),
                // Not enough sample that day: it is neither drawn nor compared with.
                BluebookFixtures.snapshot(today.minusDays(31), 2019, 3, 9_000_000, 0, null, false),
                BluebookFixtures.snapshot(today.minusDays(30), 2019, 7, 10_000_000, 0, null, false),
                BluebookFixtures.snapshot(today.minusDays(1), 2019, 6, 10_400_000, 4, 10_150_400L, false),
                // Today's row is replaced by the figure computed right now.
                BluebookFixtures.snapshot(today, 2019, 6, 10_450_000, 4, 10_150_400L, false));
        when(repository.series("CR", "HYUNDAI", "HYUNDAI.TUCSON", 2019, "CAR", today.minusDays(180), today))
                .thenReturn(history);

        BluebookViews.Guide guide = service.guide("hyundai", "tucson", 2019);

        BluebookViews.Trend trend = guide.trend();
        assertEquals(new BigDecimal("5.0"), trend.change30());
        assertEquals(new BigDecimal("-4.5"), trend.change90());
        assertEquals(today.minusDays(120), trend.since());
        assertFalse(trend.demo());
        assertEquals(5, trend.series().size());
        assertEquals(new BluebookViews.TrendPoint(today.minusDays(120), new BigDecimal("11200000"), 8),
                trend.series().get(0));
        assertEquals(new BluebookViews.TrendPoint(today, new BigDecimal("10500000"), 6), trend.series().get(4));
        // Sold figures of the last snapshot: enough sold listings, rounded closing price.
        assertEquals(new BluebookViews.Sales(90, 4, new BigDecimal("10150000"), 41, today), guide.sales());
    }

    @Test
    void withoutSnapshotsOfThenThereIsNoVariationAndFewSalesAreNotPublished() {
        published(BluebookFixtures.tucsons(2019, 6));
        when(repository.series("CR", "HYUNDAI", "HYUNDAI.TUCSON", MarketSnapshot.ALL_YEARS, "CAR",
                today.minusDays(180), today)).thenReturn(List.of(
                BluebookFixtures.snapshot(today.minusDays(50), 0, 6, 10_000_000, 0, null, true),
                BluebookFixtures.snapshot(today.minusDays(2), 0, 6, 10_300_000, 2, 9_900_000L, false)));

        BluebookViews.Guide guide = service.guide("hyundai", "tucson", null);

        assertNull(guide.year());
        assertNull(guide.trend().change30());
        assertNull(guide.trend().change90());
        assertTrue(guide.trend().demo());
        assertEquals(3, guide.trend().series().size());
        // Two sold listings: below the minimum, their closing price is not published.
        assertNull(guide.sales());
        assertNull(guide.points().yearFrom());
        // The reference prices are per year: none is looked up for the whole model.
        verify(references, never()).inForce(any(), any(), any(), any(), anyInt(), any());
    }

    @Test
    void onlyTheCategoryWithMoreListingsIsUsed() {
        List<Observation> observations = new ArrayList<>(BluebookFixtures.tucsons(2019, 6));
        observations.add(new Observation("HYUNDAI", "HYUNDAI.TUCSON", "HYUNDAI", "TUCSON", 2019, "TRUCK",
                new BigDecimal("40000000"), "CRC", 10_000));
        published(observations);

        BluebookViews.Guide guide = service.guide("hyundai", "tucson", 2019);

        assertEquals("CAR", guide.category());
        assertEquals(6, guide.listings());
        assertEquals(new BigDecimal("10500000"), guide.figures().median());
    }

    @Test
    void nothingInTheAnswerIdentifiesAListing() throws Exception {
        published(BluebookFixtures.tucsons(2019, 8));
        when(repository.series(any(), any(), any(), anyInt(), any(), any(), any())).thenReturn(List.of(
                BluebookFixtures.snapshot(today.minusDays(1), 2019, 8, 10_400_000, 4, 10_100_000L, false)));

        JsonNode json = new ObjectMapper().registerModule(new JavaTimeModule())
                .valueToTree(service.guide("hyundai", "tucson", 2019));

        List<String> names = new ArrayList<>();
        collectNames(json, names);
        for (String name : names) {
            String lower = name.toLowerCase(Locale.ROOT);
            assertFalse(lower.equals("id") || lower.endsWith("id") || lower.contains("plate")
                    || lower.contains("seller") || lower.contains("fiscal") || lower.contains("vin")
                    || lower.contains("owner") || lower.contains("user"), "unexpected field " + name);
        }
        JsonNode point = json.get("points").get("points").get(0);
        List<String> pointFields = new ArrayList<>();
        point.fieldNames().forEachRemaining(pointFields::add);
        assertEquals(List.of("price", "modelYear", "mileage", "converted"), pointFields);
    }

    private static void collectNames(JsonNode node, List<String> names) {
        if (node.isObject()) {
            Iterator<String> fields = node.fieldNames();
            while (fields.hasNext()) {
                String name = fields.next();
                names.add(name);
                collectNames(node.get(name), names);
            }
        } else if (node.isArray()) {
            node.forEach(child -> collectNames(child, names));
        }
    }

    @Test
    void aMalformedQueryIsRefused() {
        for (String[] query : new String[][] {{null, "tucson"}, {"hyundai", null}, {"hyundai", " "},
                {"hy undai", "tucson"}, {"hyundai", "tucson'--"}, {"hyundai", "x".repeat(101)}}) {
            InvalidRequestException invalid = assertThrows(InvalidRequestException.class,
                    () -> service.guide(query[0], query[1], null));
            assertEquals(BluebookErrorCodes.BLUEBOOK_QUERY_INVALID, invalid.getCode());
        }
        assertThrows(InvalidRequestException.class, () -> service.guide("hyundai", "tucson", 1890));
        assertThrows(InvalidRequestException.class, () -> service.guide("hyundai", "tucson", today.getYear() + 2));
        verify(listings, never()).published(any(), any(), any());
    }

    // ---------- Last snapshot: public list of models, pages for search engines and backoffice coverage ----------

    private void lastSnapshot() {
        LocalDate day = today.minusDays(1);
        when(repository.latestDay("CR")).thenReturn(Optional.of(day));
        MarketSnapshot hilux = new MarketSnapshot("CR", day, "TOYOTA", "TOYOTA.HILUX", "Toyota", "Hilux", 0, "CAR", 3,
                3, BigDecimal.TEN, BigDecimal.TEN, BigDecimal.TEN, BigDecimal.TEN, 1, 0, null, 90, 0, null, null,
                false);
        when(repository.ofDay("CR", day)).thenReturn(List.of(
                BluebookFixtures.snapshot(day, 0, 18, 10_400_000, 5, 10_000_000L, false),
                BluebookFixtures.snapshot(day, 2019, 9, 11_000_000, 3, 10_000_000L, false),
                BluebookFixtures.snapshot(day, 2018, 4, 9_800_000, 0, null, false),
                BluebookFixtures.snapshot(day, 2020, 5, 12_900_000, 2, 12_000_000L, false),
                hilux));
    }

    @Test
    void onlyModelsAndYearsWithEnoughSampleAreListedAndIndexed() {
        lastSnapshot();

        List<BluebookViews.ModelEntry> models = service.models(24);
        assertEquals(List.of(new BluebookViews.ModelEntry("HYUNDAI", "HYUNDAI.TUCSON", "Hyundai", "Tucson", "CAR",
                "MEDIUM", List.of(2020, 2019))), models);

        BluebookSeoPortAdapter seo = new BluebookSeoPortAdapter();
        seo.bluebookService = service;
        seo.settings = service.settings;
        List<BluebookSeoPort.GuideEntry> entries = seo.indexable();
        assertEquals(List.of(0, 2020, 2019), entries.stream().map(BluebookSeoPort.GuideEntry::modelYear).toList());
        assertTrue(entries.stream().allMatch(entry -> entry.modelKey().equals("HYUNDAI.TUCSON")));

        published(BluebookFixtures.tucsons(2019, 6));
        assertEquals(new BigDecimal("10500000"), seo.figures("HYUNDAI", "HYUNDAI.TUCSON", 2019).orElseThrow().median());
        assertTrue(seo.figures("HYUNDAI", "HYUNDAI.TUCSON", 2018).isEmpty());
        assertTrue(seo.figures("HYUNDAI", "not a model", 2018).isEmpty());
    }

    @Test
    void theBackofficeSeesWhichGroupsReachTheSampleAndWhichDoNot() {
        lastSnapshot();
        when(repository.lastRun("CR")).thenReturn(Optional.empty());
        BluebookCoverageService coverageService = new BluebookCoverageService();
        coverageService.bluebookService = service;
        coverageService.repository = repository;
        coverageService.settings = service.settings;

        BluebookViews.Coverage coverage = coverageService.coverage(null, null);

        assertEquals(today.minusDays(1), coverage.snapshotDate());
        assertNull(coverage.lastRun());
        assertEquals(2, coverage.models());
        assertEquals(1, coverage.modelsWithSample());
        assertEquals(3, coverage.yearGroups());
        assertEquals(2, coverage.yearGroupsWithSample());
        assertEquals(2, coverage.rows().size());
        BluebookViews.CoverageModel tucson = coverage.rows().get(0);
        assertTrue(tucson.enough());
        assertEquals(18, tucson.listings());
        assertEquals(List.of(new BluebookViews.CoverageYear(2020, 5, 5, true),
                new BluebookViews.CoverageYear(2019, 9, 9, true), new BluebookViews.CoverageYear(2018, 4, 4, false)),
                tucson.years());
        assertFalse(coverage.rows().get(1).enough());

        assertEquals(List.of("TOYOTA.HILUX"), coverageService.coverage(null, "INSUFFICIENT").rows().stream()
                .map(BluebookViews.CoverageModel::model).toList());
        assertEquals(List.of("HYUNDAI.TUCSON"), coverageService.coverage("tucs", null).rows().stream()
                .map(BluebookViews.CoverageModel::model).toList());
        assertNotNull(coverage);
    }
}
