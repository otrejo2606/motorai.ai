package ai.motoria.parts.dto;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** B3: the public marketplace views never carry Motoria's commission. */
class PartsCategoryViewTest {

    @Test
    void publicCategoryHasNoCommission() {
        PartsViews.Category full = new PartsViews.Category(UUID.randomUUID(), "llantas", null, "Llantas", "Tires", "tire",
                1, true, true, true, List.of(), new BigDecimal("8"), new BigDecimal("8"), List.of(), null, 12);

        PartsViews.Category shown = full.withoutCommission();

        assertNull(shown.commissionPct());
        assertNull(shown.effectiveCommissionPct());
        assertEquals("llantas", shown.code());
        assertEquals(12, shown.activeOffers());
    }
}
