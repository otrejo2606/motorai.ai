package ai.motoria.garage.repository;

import ai.motoria.garage.domain.GarageCar;
import ai.motoria.garage.domain.InsuranceStatus;
import ai.motoria.garage.domain.ReminderKind;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence only. Queries use fixed fragments with named parameters. */
@ApplicationScoped
public class GarageCarRepository implements PanacheRepositoryBase<GarageCar, UUID> {

    /** Filters of the backoffice list. */
    public enum Filter {
        ALL,
        WITH_INSURANCE,
        DECLARED,
        VERIFIED
    }

    public List<GarageCar> listByOwner(UUID ownerId) {
        return list("ownerId = :owner", Sort.ascending("createdAt"), Parameters.with("owner", ownerId));
    }

    public long countByOwner(UUID ownerId) {
        return count("ownerId = :owner", Parameters.with("owner", ownerId));
    }

    public Optional<GarageCar> findByOwnerAndPlateKey(UUID ownerId, String plateKey) {
        return find("ownerId = :owner and plateKey = :key", Parameters.with("owner", ownerId).and("key", plateKey))
                .firstResultOptional();
    }

    /**
     * Cars whose insurance expires between {@code from} and {@code until}, whose owner keeps the permission for
     * reminders and that have no reminder yet for that date. Oldest expiry first.
     */
    public List<GarageCar> dueForInsuranceReminder(LocalDate from, LocalDate until, int limit) {
        return getEntityManager().createQuery("select car from GarageCar car"
                        + " where car.insuranceExpiresOn between :from and :until"
                        + " and exists (select c.userId from ReminderConsent c where c.userId = car.ownerId"
                        + " and c.granted = true)"
                        + " and not exists (select r.id from GarageReminder r where r.carId = car.id and r.kind = :kind"
                        + " and r.dueOn = car.insuranceExpiresOn)"
                        + " order by car.insuranceExpiresOn", GarageCar.class)
                .setParameter("from", from).setParameter("until", until)
                .setParameter("kind", ReminderKind.INSURANCE_EXPIRY)
                .setMaxResults(limit).getResultList();
    }

    public PanacheQuery<GarageCar> backoffice(Filter filter, int page, int size) {
        Sort sort = Sort.descending("createdAt");
        PanacheQuery<GarageCar> query = switch (filter == null ? Filter.ALL : filter) {
            case ALL -> findAll(sort);
            case WITH_INSURANCE -> find("insuranceExpiresOn is not null", sort);
            case DECLARED -> find("insuranceStatus = :status", sort, Parameters.with("status", InsuranceStatus.DECLARED));
            case VERIFIED -> find("insuranceStatus = :status", sort, Parameters.with("status", InsuranceStatus.VERIFIED));
        };
        return query.page(page, size);
    }

    public long countWithInsurance() {
        return count("insuranceExpiresOn is not null");
    }

    public long countVerified() {
        return count("insuranceStatus = :status", Parameters.with("status", InsuranceStatus.VERIFIED));
    }

    public long countWithReminderConsent() {
        return getEntityManager().createQuery("select count(car) from GarageCar car where exists"
                + " (select c.userId from ReminderConsent c where c.userId = car.ownerId and c.granted = true)",
                Long.class).getSingleResult();
    }

    public long countOwners() {
        return getEntityManager().createQuery("select count(distinct c.ownerId) from GarageCar c", Long.class)
                .getSingleResult();
    }
}
