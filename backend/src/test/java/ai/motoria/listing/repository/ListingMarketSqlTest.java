package ai.motoria.listing.repository;

import ai.motoria.common.port.MarketQuery;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Native SQL of the market port (add-comparador-precio, design D2): only fixed fragments and named parameters, and the
 * status literal that the partial indexes need.
 */
class ListingMarketSqlTest {

    @Test
    void publishedShouldUseFixedFragmentsAndBindEveryValue() {
        UUID excluded = UUID.randomUUID();
        MarketQuery query = new MarketQuery("CR", "CRC", excluded, "Toyota", "RAV4 ", null, List.of("SUV"), List.of(),
                List.of(), new BigDecimal("1000"), null, 2018, 2022, null, null, 365, true, 60);

        ListingSearchSql.Statement statement = ListingMarketSql.published(query);

        assertTrue(statement.sql().startsWith(ListingMarketSql.SELECT_PUBLISHED));
        assertTrue(statement.sql().contains(ListingMarketSql.BRAND));
        assertTrue(statement.sql().contains(ListingMarketSql.BODY_TYPES));
        assertTrue(statement.sql().contains(ListingMarketSql.PUBLISHED_WITHIN));
        assertTrue(statement.sql().endsWith(ListingMarketSql.ORDER_BY));
        assertFalse(statement.sql().contains("Toyota"), "values are never concatenated");
        assertFalse(statement.sql().contains(ListingMarketSql.MAX_PRICE), "absent filters add nothing");
        assertEquals("toyota", statement.parameters().get("brand"));
        assertEquals("rav4", statement.parameters().get("model"));
        assertEquals(excluded, statement.parameters().get("excludeId"));
        assertEquals(List.of("SUV"), statement.parameters().get("bodyTypes"));
    }

    @Test
    void hiddenPricesShouldNeverAnswerAPriceRange() {
        MarketQuery query = new MarketQuery("CR", "CRC", null, null, null, null, List.of(), List.of(), List.of(),
                new BigDecimal("10000000"), new BigDecimal("11000000"), null, null, null, null, null, false, 60);

        String sql = ListingMarketSql.published(query).sql();

        assertTrue(sql.contains("l.price >= :minPrice AND NOT l.price_on_request"), sql);
        assertTrue(sql.contains("l.price <= :maxPrice AND NOT l.price_on_request"), sql);
    }

    @Test
    void soldShouldKeepTheStatusLiteralOfItsPartialIndex() {
        MarketQuery query = new MarketQuery("CR", "CRC", null, "Toyota", "RAV4", null, List.of(), List.of(), List.of(),
                null, null, 2018, 2022, null, null, null, true, 60);

        ListingSearchSql.Statement statement = ListingMarketSql.sold(query);

        assertTrue(statement.sql().startsWith("SELECT l.id FROM listing.listing l WHERE l.status = 'SOLD'"));
        assertFalse(statement.sql().contains(":status"));
    }

    @Test
    void aCatalogModelShouldMatchTheCodeOrTheTextOfUnmatchedListings() {
        MarketQuery query = new MarketQuery("CR", "CRC", null, "Toyota", "RAV4", null, List.of(), List.of(), List.of(),
                null, null, 2018, 2022, null, null, 365, true, 60, "TOYOTA.RAV4");

        ListingSearchSql.Statement statement = ListingMarketSql.published(query);

        assertTrue(statement.sql().contains(ListingMarketSql.MODEL_CODE_OR_TEXT), statement.sql());
        assertFalse(statement.sql().contains("WHERE l.status = 'PUBLISHED'" + ListingMarketSql.COUNTRY
                + ListingMarketSql.CURRENCY + ListingMarketSql.BRAND), "the text alone is not a condition any more");
        assertFalse(statement.sql().contains("TOYOTA.RAV4"));
        assertEquals("TOYOTA.RAV4", statement.parameters().get("modelCode"));
        assertEquals("toyota", statement.parameters().get("brand"));
        assertEquals("rav4", statement.parameters().get("model"));
    }

    @Test
    void aCatalogModelWithoutTextShouldMatchTheCodeOnly() {
        MarketQuery query = new MarketQuery("CR", "CRC", null, null, null, null, List.of(), List.of(), List.of(),
                null, null, null, null, null, null, null, false, 60, "TOYOTA.RAV4");

        ListingSearchSql.Statement statement = ListingMarketSql.published(query);

        assertTrue(statement.sql().contains(ListingMarketSql.MODEL_CODE));
        assertFalse(statement.sql().contains(":brand"));
    }
}
