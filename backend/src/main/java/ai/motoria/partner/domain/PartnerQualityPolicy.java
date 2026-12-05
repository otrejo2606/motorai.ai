package ai.motoria.partner.domain;

import java.time.Duration;
import java.util.List;

/**
 * Basic quality metrics of a partner over a window (F2 design D7): completed sessions, no-shows, cancellations,
 * average session length and ratio of rejected photos. The alert rises when the ratio exceeds the threshold with at
 * least the minimum number of completed sessions; suspending stays an administrator decision.
 */
public final class PartnerQualityPolicy {

    private PartnerQualityPolicy() {
    }

    public record Metrics(
            int completedSessions,
            int noShows,
            int cancellations,
            int photosTotal,
            int photosRejected,
            double rejectedRatio,
            long averageSessionMinutes,
            int captureAlerts,
            boolean alert) {
    }

    public static Metrics evaluate(List<Appointment> appointments, double maxRejectedRatio, int minSessions) {
        int completed = 0;
        int noShows = 0;
        int cancellations = 0;
        int photosTotal = 0;
        int photosRejected = 0;
        int captureAlerts = 0;
        long totalMinutes = 0;
        int timed = 0;
        for (Appointment appointment : appointments) {
            switch (appointment.getStatus()) {
                case COMPLETED -> {
                    completed++;
                    photosTotal += appointment.getPhotosTotal() == null ? 0 : appointment.getPhotosTotal();
                    photosRejected += appointment.getPhotosRejected() == null ? 0 : appointment.getPhotosRejected();
                    if (Boolean.TRUE.equals(appointment.getCaptureAlert())) {
                        captureAlerts++;
                    }
                    if (appointment.getCheckedInAt() != null && appointment.getCompletedAt() != null) {
                        totalMinutes += Duration.between(appointment.getCheckedInAt(), appointment.getCompletedAt()).toMinutes();
                        timed++;
                    }
                }
                case NO_SHOW -> noShows++;
                case CANCELLED -> cancellations++;
                default -> {
                    // BOOKED and CHECKED_IN are not finished yet
                }
            }
        }
        double ratio = photosTotal == 0 ? 0.0 : (double) photosRejected / photosTotal;
        boolean alert = completed >= Math.max(1, minSessions) && ratio > maxRejectedRatio;
        return new Metrics(completed, noShows, cancellations, photosTotal, photosRejected, ratio,
                timed == 0 ? 0 : totalMinutes / timed, captureAlerts, alert);
    }
}
