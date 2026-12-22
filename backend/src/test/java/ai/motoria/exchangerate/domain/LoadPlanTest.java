package ai.motoria.exchangerate.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-tipo-cambio-bccr D4: one range query from the first missing day to tomorrow. */
class LoadPlanTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 22);

    private static Set<LocalDate> days(LocalDate from, LocalDate to) {
        Set<LocalDate> days = new HashSet<>();
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            days.add(day);
        }
        return days;
    }

    @Test
    void anEmptyTableIsFilledFromNinetyDaysBack() {
        assertEquals(Optional.of(new LoadPlan.Range(TODAY.minusDays(89), TODAY.plusDays(1))),
                LoadPlan.plan(LoadTrigger.CATCH_UP, TODAY, Set.of(), 90));
    }

    @Test
    void aGapIsFilledInOneRangeFromItsFirstDay() {
        Set<LocalDate> stored = days(TODAY.minusDays(89), TODAY.minusDays(1));
        stored.remove(TODAY.minusDays(20));
        stored.remove(TODAY.minusDays(19));
        assertEquals(Optional.of(new LoadPlan.Range(TODAY.minusDays(20), TODAY.plusDays(1))),
                LoadPlan.plan(LoadTrigger.SCHEDULE, TODAY, stored, 90));
    }

    @Test
    void theCatchUpDoesNotCallForTomorrowOnly() {
        Set<LocalDate> stored = days(TODAY.minusDays(89), TODAY);
        assertTrue(LoadPlan.plan(LoadTrigger.CATCH_UP, TODAY, stored, 90).isEmpty());
        assertEquals(Optional.of(new LoadPlan.Range(TODAY.plusDays(1), TODAY.plusDays(1))),
                LoadPlan.plan(LoadTrigger.SCHEDULE, TODAY, stored, 90));
    }

    @Test
    void completeIsUpToDateButLoadNowReadsTodayAndTomorrowAgain() {
        Set<LocalDate> stored = days(TODAY.minusDays(89), TODAY.plusDays(1));
        assertTrue(LoadPlan.plan(LoadTrigger.SCHEDULE, TODAY, stored, 90).isEmpty());
        assertEquals(Optional.of(new LoadPlan.Range(TODAY, TODAY.plusDays(1))),
                LoadPlan.plan(LoadTrigger.MANUAL, TODAY, stored, 90));
        stored.remove(TODAY.minusDays(5));
        assertEquals(Optional.of(new LoadPlan.Range(TODAY.minusDays(5), TODAY.plusDays(1))),
                LoadPlan.plan(LoadTrigger.MANUAL, TODAY, stored, 90));
    }
}
