package ai.motoria.appointment.repository;

import ai.motoria.appointment.domain.Appointment;
import ai.motoria.appointment.domain.AppointmentStatus;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Page;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Persistence only. Fixed query fragments with named parameters (no request text in the query).
 */
@ApplicationScoped
public class AppointmentRepository implements PanacheRepositoryBase<Appointment, UUID> {

    private static final String ACTIVE_FOR_VEHICLE = "vehicleId = :vehicleId and status in :active and ((startsAt < :to and endsAt > :from) or (proposedStartsAt is not null and proposedStartsAt < :to and proposedEndsAt > :from))";

    /**
     * Active appointments of the vehicle whose slot, or proposed slot, touches the range: the slots they hold.
     */
    public List<Appointment> listActiveForVehicle(UUID vehicleId, Instant from, Instant to) {
        return list(ACTIVE_FOR_VEHICLE,
                Parameters.with("vehicleId", vehicleId)
                        .and("active", AppointmentStatus.ACTIVE)
                        .and("from", from)
                        .and("to", to));
    }

    public boolean buyerHasActive(UUID listingId, UUID buyerId) {
        return count("listingId = :listingId and buyerId = :buyerId and status in :active",
                Parameters.with("listingId", listingId)
                        .and("buyerId", buyerId)
                        .and("active", AppointmentStatus.ACTIVE)) > 0;
    }

    public PanacheQuery<Appointment> pageByBuyer(UUID buyerId, int page, int size) {
        return find("buyerId = :userId", Sort.descending("startsAt"), Parameters.with("userId", buyerId))
                .page(Page.of(page, size));
    }

    public PanacheQuery<Appointment> pageBySeller(UUID sellerId, int page, int size) {
        return find("sellerId = :userId", Sort.descending("startsAt"), Parameters.with("userId", sellerId))
                .page(Page.of(page, size));
    }

    /** Backoffice tray: the next visits first. */
    public PanacheQuery<Appointment> pageByStatuses(Collection<AppointmentStatus> statuses, int page, int size) {
        return find("status in :statuses", Sort.ascending("startsAt").and("id"),
                Parameters.with("statuses", statuses))
                .page(Page.of(page, size));
    }
}
