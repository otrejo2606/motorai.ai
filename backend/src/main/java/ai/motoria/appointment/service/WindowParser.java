package ai.motoria.appointment.service;

import ai.motoria.appointment.domain.AvailabilityRules;
import ai.motoria.appointment.domain.WeeklyWindow;
import ai.motoria.appointment.dto.WeeklyWindowDto;
import ai.motoria.appointment.exception.AppointmentErrorCodes;
import ai.motoria.common.exception.InvalidRequestException;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Turns the windows of a request into domain windows and checks them with {@link AvailabilityRules}; any problem gives
 * HTTP 400 with {@code code} and the APPOINTMENT_WINDOW_* codes in details. Nothing is stored when it fails.
 */
final class WindowParser {

    private WindowParser() {
    }

    static List<WeeklyWindow> parse(List<WeeklyWindowDto> dtos, String code) {
        List<WeeklyWindow> windows = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        for (WeeklyWindowDto dto : dtos) {
            Optional<LocalTime> start = WeeklyWindow.parseTime(dto.startsAt());
            Optional<LocalTime> end = WeeklyWindow.parseTime(dto.endsAt());
            if (dto.day() == null || start.isEmpty() || end.isEmpty()) {
                if (!problems.contains(AppointmentErrorCodes.APPOINTMENT_WINDOW_RANGE_INVALID)) {
                    problems.add(AppointmentErrorCodes.APPOINTMENT_WINDOW_RANGE_INVALID);
                }
                continue;
            }
            windows.add(new WeeklyWindow(dto.day(), start.get(), end.get()));
        }
        for (String problem : AvailabilityRules.windowProblems(windows)) {
            if (!problems.contains(problem)) {
                problems.add(problem);
            }
        }
        if (!problems.isEmpty()) {
            throw new InvalidRequestException(code, "The time windows are not valid", problems);
        }
        return windows;
    }
}
