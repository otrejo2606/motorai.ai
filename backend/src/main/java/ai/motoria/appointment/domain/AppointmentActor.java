package ai.motoria.appointment.domain;

/**
 * Who acts on an appointment: the buyer, the seller or Motoria (backoffice operator). It decides the cancelled status.
 */
public enum AppointmentActor {
    BUYER(AppointmentStatus.CANCELLED_BY_BUYER),
    SELLER(AppointmentStatus.CANCELLED_BY_SELLER),
    MOTORIA(AppointmentStatus.CANCELLED_BY_MOTORIA);

    private final AppointmentStatus cancelledStatus;

    AppointmentActor(AppointmentStatus cancelledStatus) {
        this.cancelledStatus = cancelledStatus;
    }

    public AppointmentStatus cancelledStatus() {
        return cancelledStatus;
    }
}
