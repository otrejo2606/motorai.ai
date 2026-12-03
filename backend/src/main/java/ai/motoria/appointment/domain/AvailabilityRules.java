package ai.motoria.appointment.domain;

import ai.motoria.appointment.exception.AppointmentErrorCodes;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Checks of the weekly windows (seller availability and safe point hours) and of the blocked dates
 * (add-citas-y-compraventa, design D5). Returns problem codes; empty means valid.
 */
public final class AvailabilityRules {

    /** Up to four windows a day. */
    public static final int MAX_WINDOWS = 28;
    public static final int MAX_BLOCKED_DATES = 60;
    /** Blocked dates more than a year ahead make no sense for a listing. */
    public static final int MAX_DAYS_AHEAD = 366;

    private AvailabilityRules() {
    }

    public static List<String> windowProblems(List<WeeklyWindow> windows) {
        Set<String> problems = new LinkedHashSet<>();
        if (windows.size() > MAX_WINDOWS) {
            problems.add(AppointmentErrorCodes.APPOINTMENT_TOO_MANY_WINDOWS);
        }
        for (int index = 0; index < windows.size(); index++) {
            WeeklyWindow window = windows.get(index);
            if (!window.isValidRange()) {
                problems.add(AppointmentErrorCodes.APPOINTMENT_WINDOW_RANGE_INVALID);
                continue;
            }
            for (int other = index + 1; other < windows.size(); other++) {
                if (windows.get(other).isValidRange() && window.overlaps(windows.get(other))) {
                    problems.add(AppointmentErrorCodes.APPOINTMENT_WINDOW_OVERLAP);
                }
            }
        }
        return new ArrayList<>(problems);
    }

    public static List<String> blockedDateProblems(Collection<LocalDate> dates, LocalDate today) {
        Set<String> problems = new LinkedHashSet<>();
        if (dates.size() > MAX_BLOCKED_DATES) {
            problems.add(AppointmentErrorCodes.APPOINTMENT_BLOCKED_DATE_INVALID);
        }
        LocalDate limit = today.plusDays(MAX_DAYS_AHEAD);
        for (LocalDate date : dates) {
            if (date == null || date.isBefore(today) || date.isAfter(limit)) {
                problems.add(AppointmentErrorCodes.APPOINTMENT_BLOCKED_DATE_INVALID);
            }
        }
        return new ArrayList<>(problems);
    }
}
