package ai.motoria.garage.repository;

import ai.motoria.common.port.WhatsAppNoticePort;
import ai.motoria.garage.domain.GarageReminder;
import ai.motoria.garage.domain.ReminderKind;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/** Persistence only. */
@ApplicationScoped
public class GarageReminderRepository implements PanacheRepositoryBase<GarageReminder, UUID> {

    public boolean exists(UUID carId, ReminderKind kind, LocalDate dueOn) {
        return count("carId = :car and kind = :kind and dueOn = :due",
                Parameters.with("car", carId).and("kind", kind).and("due", dueOn)) > 0;
    }

    public Optional<GarageReminder> findSent(UUID carId, ReminderKind kind, LocalDate dueOn) {
        return find("carId = :car and kind = :kind and dueOn = :due",
                Parameters.with("car", carId).and("kind", kind).and("due", dueOn)).firstResultOptional();
    }

    public long countByCar(UUID carId) {
        return count("carId = :car", Parameters.with("car", carId));
    }

    public long countWhatsApp(WhatsAppNoticePort.Outcome outcome) {
        return count("whatsapp = :outcome", Parameters.with("outcome", outcome));
    }

    public long deleteByCar(UUID carId) {
        return delete("carId = :car", Parameters.with("car", carId));
    }
}
