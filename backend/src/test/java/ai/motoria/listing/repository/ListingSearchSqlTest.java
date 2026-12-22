package ai.motoria.listing.repository;

import ai.motoria.listing.domain.ListingFacetGroup;
import ai.motoria.listing.domain.ListingFilter;
import ai.motoria.listing.domain.ListingSort;
import ai.motoria.listing.dto.ListingSearchRequest;
import ai.motoria.listing.service.ListingSearchParser;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * SQL of the public search and its facets (add-busqueda-dinamica, design D2 and D3): request values only travel as
 * named parameters, never inside the SQL text, and each facet leaves out its own group.
 */
class ListingSearchSqlTest {

    private static final String HOSTILE = "Toyota' OR '1'='1";

    @Test
    void requestValuesShouldNeverAppearInTheSqlText() {
        ListingSearchRequest request = new ListingSearchRequest();
        request.brand = List.of(HOSTILE);
        request.model = List.of("Nissan:Frontier'; DROP TABLE listing.listing; --");
        request.q = "hilux'--";

        ListingFilter filter = ListingSearchParser.parse(request, "CRC");
        ListingSearchSql.Statement statement = ListingSearchSql.searchIds(filter, ListingSort.PRICE_ASC);

        assertFalse(statement.sql().toLowerCase().contains("toyota"));
        assertFalse(statement.sql().contains("DROP"));
        assertFalse(statement.sql().contains("hilux"));
        assertEquals(List.of(HOSTILE.toLowerCase()), statement.parameters().get("brands"));
        assertEquals("%hilux'--%", statement.parameters().get("text0"));
        assertTrue(statement.sql().contains("lower(l.brand) IN (:brands)"));
        assertTrue(statement.sql().contains(" ORDER BY l.price_on_request, CASE WHEN l.price_on_request THEN NULL"
                + " ELSE l.price_crc END ASC NULLS LAST, l.id"));
    }

    @Test
    void hiddenPricesShouldNeverAnswerAPriceRangeNorTheSlider() {
        ListingSearchRequest request = new ListingSearchRequest();
        request.minPrice = "10000000";
        request.maxPrice = "11000000";
        ListingFilter filter = ListingSearchParser.parse(request, "CRC");

        assertTrue(ListingSearchSql.searchIds(filter, ListingSort.NEWEST).sql().contains("NOT l.price_on_request"));
        assertTrue(ListingSearchSql.count(filter).sql().contains("NOT l.price_on_request"));
        String stats = ListingSearchSql.priceStats(ListingFilter.none()).sql();
        assertTrue(stats.contains("WHERE l.status = 'PUBLISHED' AND NOT l.price_on_request"), stats);
        assertTrue(ListingSearchSql.searchIds(ListingFilter.none(), ListingSort.PRICE_DESC).sql().contains(
                "ORDER BY l.price_on_request, CASE WHEN l.price_on_request THEN NULL ELSE l.price_crc END DESC"));
    }

    @Test
    void onlyPublishedListingsShouldEverBeRead() {
        ListingFilter filter = ListingFilter.none();
        for (ListingSearchSql.Statement statement : List.of(
                ListingSearchSql.searchIds(filter, ListingSort.RELEVANCE),
                ListingSearchSql.count(filter),
                ListingSearchSql.brandFacet(filter),
                ListingSearchSql.catalogFacet(ListingFacetGroup.FUEL, filter),
                ListingSearchSql.flagFacets(filter),
                ListingSearchSql.priceStats(filter),
                ListingSearchSql.rangeStats(filter),
                ListingSearchSql.certificationFacet(filter))) {
            assertTrue(statement.sql().contains("FROM listing.listing l WHERE l.status = 'PUBLISHED'"), statement.sql());
        }
    }

    @Test
    void noFilterShouldGiveNoConditions() {
        ListingSearchSql.Statement where = ListingSearchSql.where(ListingFilter.none(), Set.of());

        assertEquals("", where.sql());
        assertTrue(where.parameters().isEmpty());
    }

    @Test
    void multiValueGroupsShouldBeListsAndFeaturesShouldUseContainment() {
        ListingSearchRequest request = new ListingSearchRequest();
        request.fuel = List.of("DIESEL", "GASOLINE");
        request.drivetrain = List.of("FOUR_WD");
        request.feature = List.of("SUNROOF", "AIR_CONDITIONING");
        request.taxPaid = "true";
        request.singleOwner = "true";
        request.plateLastDigit = List.of("3", "7");

        ListingSearchSql.Statement where = ListingSearchSql.where(ListingSearchParser.parse(request, "CRC"), Set.of());

        assertTrue(where.sql().contains(" AND l.fuel IN (:fuels)"));
        assertEquals(List.of("GASOLINE", "DIESEL"), where.parameters().get("fuels"));
        assertEquals(List.of("FOUR_WD"), where.parameters().get("drivetrains"));
        assertTrue(where.sql().contains(" AND l.vehicle_features @> CAST(:features AS jsonb)"));
        assertEquals("[" + quoted("AIR_CONDITIONING") + "," + quoted("SUNROOF") + "]", where.parameters().get("features"));
        assertTrue(where.sql().contains(" AND l.vehicle_features @> CAST(:singleOwnerFeature AS jsonb)"));
        assertTrue(where.sql().contains(" AND l.tax_paid = TRUE"));
        assertEquals(List.of(3, 7), where.parameters().get("plateDigits"));
    }

    @Test
    void brandAndModelsShouldMatchAsOneHierarchicalGroup() {
        ListingSearchRequest request = new ListingSearchRequest();
        request.brand = List.of("Nissan");
        request.model = List.of("Toyota:Hilux", "Corolla");

        ListingFilter filter = ListingSearchParser.parse(request, "CRC");
        ListingSearchSql.Statement where = ListingSearchSql.where(filter, Set.of());

        assertTrue(where.sql().contains(" AND (lower(l.brand) IN (:brands) OR (lower(l.brand) || ':' || lower(l.model)) IN"
                + " (:brandModels) OR lower(l.model) IN (:looseModels))"));
        assertEquals(List.of("nissan"), where.parameters().get("brands"));
        assertEquals(List.of("toyota:hilux"), where.parameters().get("brandModels"));
        assertEquals(List.of("corolla"), where.parameters().get("looseModels"));

        ListingSearchSql.Statement withoutModels = ListingSearchSql.where(filter, Set.of(ListingFacetGroup.MODEL));
        assertTrue(withoutModels.sql().contains(" AND (lower(l.brand) IN (:selectedBrands))"));
        assertEquals(List.of("nissan", "toyota"), withoutModels.parameters().get("selectedBrands"));
    }

    @Test
    void aFacetShouldLeaveOutOnlyItsOwnGroup() {
        ListingSearchRequest request = new ListingSearchRequest();
        request.brand = List.of("Toyota", "Nissan");
        request.fuel = List.of("DIESEL");
        request.drivetrain = List.of("FOUR_WD");

        ListingFilter filter = ListingSearchParser.parse(request, "CRC");

        ListingSearchSql.Statement fuel = ListingSearchSql.catalogFacet(ListingFacetGroup.FUEL, filter);
        assertFalse(fuel.sql().contains(":fuels"));
        assertTrue(fuel.sql().contains(":drivetrains"));
        assertTrue(fuel.sql().contains(":brands"));
        assertTrue(fuel.sql().startsWith("SELECT l.fuel, count(*)"));
        assertTrue(fuel.sql().contains("GROUP BY l.fuel"));

        // Choosing Toyota and Nissan keeps the counts of the other brands: the brand facet ignores brand and model.
        ListingSearchSql.Statement brands = ListingSearchSql.brandFacet(filter);
        assertFalse(brands.sql().contains(":brands"));
        assertTrue(brands.sql().contains(":fuels"));
        assertTrue(brands.sql().contains("count(*) FILTER (WHERE TRUE"));
        assertTrue(brands.sql().contains("GROUP BY lower(l.brand)"));
    }

    @Test
    void theModelFacetShouldListTheModelsOfTheChosenBrands() {
        assertNull(ListingSearchSql.modelFacet(ListingFilter.none()));

        ListingSearchRequest request = new ListingSearchRequest();
        request.model = List.of("Toyota:Hilux");
        ListingSearchSql.Statement models = ListingSearchSql.modelFacet(ListingSearchParser.parse(request, "CRC"));

        assertTrue(models.sql().contains("lower(l.brand) IN (:facetBrands)"));
        assertFalse(models.sql().contains(":brandModels"));
        assertEquals(List.of("toyota"), models.parameters().get("facetBrands"));
    }

    @Test
    void flagFacetsShouldLeaveOutTheirOwnFlagButKeepTheOthers() {
        ListingSearchRequest request = new ListingSearchRequest();
        request.taxPaid = "true";
        request.negotiable = "true";

        ListingSearchSql.Statement flags = ListingSearchSql.flagFacets(ListingSearchParser.parse(request, "CRC"));

        // Seven counts (add-citas-y-compraventa adds the notarial transfer); the marchamo count keeps the negotiable
        // filter and the negotiable count keeps the marchamo one.
        assertEquals(7, flags.sql().split("count[(][*][)] FILTER").length - 1);
        assertTrue(flags.sql().contains("FILTER (WHERE TRUE AND l.negotiable = TRUE AND l.tax_paid = TRUE)"));
        assertTrue(flags.sql().contains("FILTER (WHERE TRUE AND l.tax_paid = TRUE AND l.negotiable = TRUE)"));
        assertTrue(flags.sql().contains(
                "FILTER (WHERE TRUE AND l.tax_paid = TRUE AND l.negotiable = TRUE AND l.includes_notarial_transfer = TRUE)"));
        assertEquals("REGISTRY_VERIFIED", flags.parameters().get("certifiedLevel"));
    }

    @Test
    void theNotarialTransferFlagShouldOnlyFilterWhenTrue() {
        ListingSearchRequest request = new ListingSearchRequest();
        request.notarialTransfer = "true";

        ListingFilter filter = ListingSearchParser.parse(request, "CRC");
        ListingSearchSql.Statement where = ListingSearchSql.where(filter, Set.of());

        assertTrue(filter.notarialTransfer());
        assertEquals(" AND l.includes_notarial_transfer = TRUE", where.sql());
        assertTrue(where.parameters().isEmpty());
        assertEquals("", ListingSearchSql.where(filter, Set.of(ListingFacetGroup.NOTARIAL_TRANSFER)).sql());

        request.notarialTransfer = "false";
        assertFalse(ListingSearchParser.parse(request, "CRC").notarialTransfer());
    }

    @Test
    void theCertificationShouldFilterByMinimumRankWithAValidCertificate() {
        ListingSearchRequest request = new ListingSearchRequest();
        request.certification = "PARTNER_INSPECTED";
        request.fuel = List.of("DIESEL");

        ListingFilter filter = ListingSearchParser.parse(request, "CRC");
        ListingSearchSql.Statement where = ListingSearchSql.where(filter, Set.of());

        assertTrue(where.sql().contains(ListingSearchSql.CERTIFICATION_CONDITION));
        assertEquals(2, where.parameters().get("minCertificationRank"));
        assertFalse(where.sql().contains("PARTNER_INSPECTED"));
        assertEquals(" AND l.fuel IN (:fuels)",
                ListingSearchSql.where(filter, Set.of(ListingFacetGroup.CERTIFICATION)).sql());
    }

    @Test
    void theCertificationFacetShouldCountEveryLevelWithoutItsOwnFilter() {
        ListingSearchRequest request = new ListingSearchRequest();
        request.certification = "MOTORIA_CERTIFIED";
        request.taxPaid = "true";

        ListingSearchSql.Statement facet = ListingSearchSql.certificationFacet(ListingSearchParser.parse(request, "CRC"));

        assertEquals(3, facet.sql().split("count[(][*][)] FILTER").length - 1);
        assertFalse(facet.sql().contains(":minCertificationRank"));
        assertTrue(facet.sql().contains("FILTER (WHERE TRUE AND l.tax_paid = TRUE"
                + ListingSearchSql.CERTIFICATION_FACET_FRAGMENTS[0] + ")"));
        assertEquals(1, facet.parameters().get("certificationRankAi"));
        assertEquals(2, facet.parameters().get("certificationRankPartner"));
        assertEquals(3, facet.parameters().get("certificationRankMotoria"));
    }

    @Test
    void relevanceShouldPutCertifiedListingsFirst() {
        assertTrue(ListingSearchSql.orderBy(ListingSort.RELEVANCE).startsWith("l.certification_rank DESC, l.trust_level DESC"));
    }

    @Test
    void thePriceRangeShouldCompareEveryListingInTheCurrencyTheBuyerChose() {
        ListingSearchRequest request = new ListingSearchRequest();
        request.currency = "USD";
        request.minPrice = "9000";
        request.maxPrice = "20000";

        ListingFilter filter = ListingSearchParser.parse(request, "CRC");
        ListingSearchSql.Statement where = ListingSearchSql.where(filter, Set.of());

        // Audit finding 5: listings of both currencies, by their price in dollars (V122); no currency condition.
        assertTrue(where.sql().contains(" AND NOT l.price_on_request AND l.price_usd >= :minPrice"
                + " AND l.price_usd <= :maxPrice"), where.sql());
        assertFalse(where.sql().contains("l.currency"), where.sql());
        assertFalse(where.parameters().containsKey("priceCurrency"));
        assertEquals(new java.math.BigDecimal("20000"), where.parameters().get("maxPrice"));
        Map<String, Object> stats = ListingSearchSql.priceStats(filter).parameters();
        assertFalse(stats.containsKey("maxPrice"));
    }

    @Test
    void aRangeInColonesShouldUseThePriceInColones() {
        ListingSearchRequest request = new ListingSearchRequest();
        request.maxPrice = "9000000";

        ListingSearchSql.Statement where = ListingSearchSql.where(ListingSearchParser.parse(request, "CRC"), Set.of());

        assertTrue(where.sql().contains(" AND NOT l.price_on_request AND l.price_crc <= :maxPrice"), where.sql());
        assertFalse(where.sql().contains("price_usd"), where.sql());
    }

    @Test
    void thePriceColumnShouldBeAConstantChosenByTheCurrency() {
        assertEquals("l.price_crc", ListingSearchSql.priceColumn("CRC"));
        assertEquals("l.price_usd", ListingSearchSql.priceColumn("USD"));
        assertEquals(null, ListingSearchSql.priceColumn("EUR"));
        assertEquals(null, ListingSearchSql.priceColumn(null));
    }

    @Test
    void thePriceOrdersShouldCompareColonesAndLeaveListingsWithoutNormalizedPriceLast() {
        assertEquals("l.price_on_request, CASE WHEN l.price_on_request THEN NULL ELSE l.price_crc END ASC NULLS LAST,"
                + " l.id", ListingSearchSql.orderBy(ListingSort.PRICE_ASC));
        assertEquals("l.price_on_request, CASE WHEN l.price_on_request THEN NULL ELSE l.price_crc END DESC NULLS LAST,"
                + " l.id", ListingSearchSql.orderBy(ListingSort.PRICE_DESC));
    }

    @Test
    void thePriceStatsShouldGiveTheRangeOfEveryListingInEachCurrency() {
        String stats = ListingSearchSql.priceStats(ListingFilter.none()).sql();

        assertTrue(stats.startsWith("SELECT c.currency, min(CASE c.currency WHEN 'CRC' THEN p.price_crc"
                + " ELSE p.price_usd END)"), stats);
        assertTrue(stats.contains("FROM (SELECT l.price_crc, l.price_usd FROM listing.listing l"
                + " WHERE l.status = 'PUBLISHED' AND NOT l.price_on_request) p"
                + " CROSS JOIN (VALUES ('CRC'), ('USD')) AS c(currency) GROUP BY c.currency"), stats);
        assertTrue(stats.endsWith(" > 0 ORDER BY c.currency"), stats);
    }

    @Test
    void rangeStatsShouldLeaveOutEachOwnRange() {
        ListingSearchRequest request = new ListingSearchRequest();
        request.yearFrom = "2015";
        request.maxMileage = "90000";

        ListingSearchSql.Statement ranges = ListingSearchSql.rangeStats(ListingSearchParser.parse(request, "CRC"));

        assertTrue(ranges.sql().contains("min(l.model_year) FILTER (WHERE TRUE AND l.mileage <= :maxMileage)"));
        assertTrue(ranges.sql().contains("min(l.mileage) FILTER (WHERE TRUE AND l.model_year >= :yearFrom)"));
        assertEquals(2015, ranges.parameters().get("yearFrom"));
    }

    @Test
    void everySortShouldHaveAStableTieBreaker() {
        for (ListingSort sort : ListingSort.values()) {
            assertTrue(ListingSearchSql.orderBy(sort).endsWith("l.id"), sort.name());
        }
        assertEquals(ListingSearchSql.orderBy(ListingSort.RELEVANCE), ListingSearchSql.orderBy(null));
    }

    @Test
    void theFreeTextShouldUseOneFixedFragmentPerWord() {
        ListingSearchRequest request = new ListingSearchRequest();
        request.q = "Hilux diésel";

        ListingSearchSql.Statement where = ListingSearchSql.where(ListingSearchParser.parse(request, "CRC"), Set.of());

        assertEquals(ListingSearchSql.TEXT_FRAGMENTS[0] + ListingSearchSql.TEXT_FRAGMENTS[1], where.sql());
        assertEquals("%hilux%", where.parameters().get("text0"));
        assertEquals("%diesel%", where.parameters().get("text1"));
        assertEquals(ListingSearchSql.ACCENT_TO.length(), ((String) where.parameters().get("accentFrom")).length());
    }

    private static String quoted(String code) {
        return '"' + code + '"';
    }

    @Test
    void onlyCatalogGroupsShouldHaveAFacetColumn() {
        assertEquals("l.plate_last_digit", ListingSearchSql.facetColumn(ListingFacetGroup.PLATE_DIGIT));
        assertThrows(IllegalArgumentException.class, () -> ListingSearchSql.facetColumn(ListingFacetGroup.PRICE));
    }

    // ---------- Catalog codes (add-catalogo-vehiculos, design D6) ----------

    private static ListingFilter catalogFilter(List<String> makes, List<String> models, List<String> versions) {
        ListingSearchRequest request = new ListingSearchRequest();
        request.make = makes;
        request.modelCode = models;
        request.version = versions;
        return ListingSearchParser.parse(request, "CRC");
    }

    @Test
    void catalogCodesShouldMatchTheCodeOrTheSlugOfTheText() {
        ListingFilter filter = catalogFilter(List.of("NISSAN", "TOYOTA"), List.of("TOYOTA.COROLLA"), List.of());

        // TOYOTA is chosen through one of its models: only NISSAN stays as a make alone.
        assertEquals(List.of("NISSAN"), filter.makeCodes());
        assertEquals(List.of("NISSAN", "TOYOTA"), filter.selectedMakeCodes());
        ListingSearchSql.Statement statement = ListingSearchSql.searchIds(filter, ListingSort.NEWEST);
        assertTrue(statement.sql().contains(ListingSearchSql.MAKE_KEY + " IN (:makeCodes)"), statement.sql());
        assertTrue(statement.sql().contains(ListingSearchSql.MODEL_KEY + " IN (:modelCodes)"), statement.sql());
        assertTrue(ListingSearchSql.MAKE_KEY.startsWith("coalesce(l.catalog_make_code, "));
        assertEquals(List.of("NISSAN"), statement.parameters().get("makeCodes"));
        assertEquals(List.of("TOYOTA.COROLLA"), statement.parameters().get("modelCodes"));
        assertEquals(ListingSearchSql.SLUG_FROM, statement.parameters().get("slugFrom"));
        assertEquals(ListingSearchSql.SLUG_TO, statement.parameters().get("slugTo"));
        assertEquals(ListingSearchSql.SLUG_FROM.length(), ListingSearchSql.SLUG_TO.length());
        assertFalse(statement.sql().contains("NISSAN"));
    }

    @Test
    void theOldBrandAndModelParametersShouldStillWork() {
        ListingSearchRequest request = new ListingSearchRequest();
        request.brand = List.of("Toyota");
        request.model = List.of("Nissan:Frontier");
        ListingFilter filter = ListingSearchParser.parse(request, "CRC");

        ListingSearchSql.Statement statement = ListingSearchSql.count(filter);
        assertTrue(statement.sql().contains("lower(l.brand) IN (:brands)"));
        assertFalse(statement.sql().contains("catalog_make_code"));
        assertNull(statement.parameters().get("slugFrom"));
    }

    @Test
    void aVersionShouldFilterByItsCodeOnlyAndBeItsOwnGroup() {
        ListingFilter filter = catalogFilter(List.of(), List.of("TOYOTA.COROLLA"),
                List.of("TOYOTA.COROLLA.2020.XEI"));

        assertTrue(ListingSearchSql.count(filter).sql().contains(" AND l.catalog_version_code IN (:versionCodes)"));
        ListingSearchSql.Statement versions = ListingSearchSql.versionFacet(filter);
        assertFalse(versions.sql().contains("IN (:versionCodes)"), "the version facet leaves out its own filter");
        assertTrue(versions.sql().contains(ListingSearchSql.MODEL_KEY + " IN (:modelCodes)"));
        assertEquals(List.of("TOYOTA.COROLLA"), versions.parameters().get("facetModels"));
    }

    @Test
    void theMakeFacetShouldLeaveOutMakeModelAndVersion() {
        ListingFilter filter = catalogFilter(List.of("NISSAN"), List.of("TOYOTA.COROLLA"),
                List.of("TOYOTA.COROLLA.2020.XEI"));

        ListingSearchSql.Statement makes = ListingSearchSql.makeFacet(filter);
        assertFalse(makes.sql().contains("(:makeCodes)"));
        assertFalse(makes.sql().contains("(:modelCodes)"));
        assertFalse(makes.sql().contains("(:versionCodes)"));
        assertTrue(makes.sql().contains("FROM listing.listing l WHERE l.status = 'PUBLISHED'"));
        assertTrue(makes.sql().contains("GROUP BY 1"));

        ListingSearchSql.Statement models = ListingSearchSql.catalogModelFacet(filter);
        assertEquals(List.of("NISSAN", "TOYOTA"), models.parameters().get("facetMakes"));
        assertFalse(models.sql().contains("(:modelCodes)"));
    }

    @Test
    void noMakeOrModelMeansNoModelOrVersionList() {
        ListingFilter filter = ListingFilter.none();
        assertNull(ListingSearchSql.catalogModelFacet(filter));
        assertNull(ListingSearchSql.versionFacet(filter));
        assertTrue(ListingSearchSql.makeFacet(filter).sql().contains("count(*) FILTER (WHERE TRUE)"));
    }

    @Test
    void badCatalogCodesShouldBeRejected() {
        for (String bad : List.of("toyota", "TOYOTA'--", "TOYOTA..COROLLA", ".TOYOTA", "TOYOTA.")) {
            ListingSearchRequest request = new ListingSearchRequest();
            request.make = List.of(bad);
            assertThrows(ai.motoria.common.exception.InvalidRequestException.class,
                    () -> ListingSearchParser.parse(request, "CRC"), bad);
        }
        ListingSearchRequest model = new ListingSearchRequest();
        model.modelCode = List.of("TOYOTA");
        assertThrows(ai.motoria.common.exception.InvalidRequestException.class,
                () -> ListingSearchParser.parse(model, "CRC"), "a model code needs its make");
        assertTrue(ListingSearchParser.validCode("LAND-ROVER.RANGE-ROVER.2020.HSE", 2));
    }

    @Test
    void shortcutsFilterPremiumMakesDealersAndNewVehicles() {
        ListingSearchRequest request = new ListingSearchRequest();
        request.premium = "true";
        request.sellerKind = "DEALER";
        request.stock = "NEW";

        ListingFilter filter = ListingSearchParser.parse(request, "CRC");
        ListingSearchSql.Statement where = ListingSearchSql.where(filter, Set.of());

        // add-gama-alta-coleccion: «premium» is the «Gama alta» segment decided by the high-end module.
        assertTrue(where.sql().contains(" AND l.high_end"));
        assertTrue(where.sql().contains("l.seller_kind = :sellerKind"));
        assertTrue(where.sql().contains("l.stock = :stock"));
        assertEquals("DEALER", where.parameters().get("sellerKind"));
        assertEquals("NEW", where.parameters().get("stock"));

        ListingSearchRequest unknown = new ListingSearchRequest();
        unknown.stock = "SEMI_NEW";
        assertThrows(ai.motoria.common.exception.InvalidRequestException.class,
                () -> ListingSearchParser.parse(unknown, "CRC"));
    }
}
