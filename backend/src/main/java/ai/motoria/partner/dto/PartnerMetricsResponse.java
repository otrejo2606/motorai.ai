package ai.motoria.partner.dto;

public record PartnerMetricsResponse(
        int windowDays,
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
