package ai.motoria.exchangerate.domain;

import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;

/**
 * Which dates to ask the BCCR for (add-tipo-cambio-bccr, design D4): one range query from the first day missing in
 * the window to tomorrow (the BCCR publishes the next day's rate in the afternoon). The window is the last
 * {@code windowDays} days up to today.
 * <ul>
 *     <li>CATCH_UP (after start): only when a day up to today is missing, so a restart before the BCCR publishes
 *     tomorrow does not call;</li>
 *     <li>SCHEDULE: also when only tomorrow is missing;</li>
 *     <li>MANUAL («Cargar ahora»): always, at least today and tomorrow, so a corrected rate is read again.</li>
 * </ul>
 */
public final class LoadPlan {

    public record Range(LocalDate from, LocalDate to) {
    }

    private LoadPlan() {
    }

    public static Optional<Range> plan(LoadTrigger trigger, LocalDate today, Set<LocalDate> stored, int windowDays) {
        LocalDate tomorrow = today.plusDays(1);
        LocalDate end = trigger == LoadTrigger.CATCH_UP ? today : tomorrow;
        LocalDate firstMissing = null;
        for (LocalDate day = today.minusDays(Math.max(1, windowDays) - 1L); !day.isAfter(end); day = day.plusDays(1)) {
            if (!stored.contains(day)) {
                firstMissing = day;
                break;
            }
        }
        if (trigger == LoadTrigger.MANUAL) {
            LocalDate from = firstMissing == null || firstMissing.isAfter(today) ? today : firstMissing;
            return Optional.of(new Range(from, tomorrow));
        }
        return firstMissing == null ? Optional.empty() : Optional.of(new Range(firstMissing, tomorrow));
    }
}
