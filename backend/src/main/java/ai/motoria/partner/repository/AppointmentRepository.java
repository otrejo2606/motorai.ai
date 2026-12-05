package ai.motoria.partner.repository;

import ai.motoria.partner.domain.Appointment;
import ai.motoria.partner.domain.AppointmentStatus;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Persistence only. Queries use fixed fragments with named parameters.
 */
@ApplicationScoped
public class AppointmentRepository implements PanacheRepositoryBase<Appointment, UUID> {

    private static final List<AppointmentStatus> ACTIVE = List.of(AppointmentStatus.BOOKED, AppointmentStatus.CHECKED_IN);

    /**
     * Start times of the active appointments of a partner in [from, to).
     */
    public List<Instant> activeStarts(UUID partnerId, Instant from, Instant to) {
        return find("partnerId = :partner and status in :statuses and startsAt >= :from and startsAt < :to",
                Parameters.with("partner", partnerId).and("statuses", ACTIVE).and("from", from).and("to", to))
                .list()
                .stream()
                .map(Appointment::getStartsAt)
                .toList();
    }

    public PanacheQuery<Appointment> findByPartnersBetween(List<UUID> partnerIds, Instant from, Instant to, int page,
                                                           int size) {
        return find("partnerId in :partners and startsAt >= :from and startsAt < :to", Sort.ascending("startsAt"),
                Parameters.with("partners", partnerIds).and("from", from).and("to", to))
                .page(page, size);
    }

    public List<Appointment> listByPartnerSince(UUID partnerId, Instant since) {
        return list("partnerId = :partner and startsAt >= :since",
                Parameters.with("partner", partnerId).and("since", since));
    }
}
