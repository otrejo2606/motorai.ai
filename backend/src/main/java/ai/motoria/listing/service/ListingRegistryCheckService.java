package ai.motoria.listing.service;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.NotificationPort.NotificationType;
import ai.motoria.common.port.OwnershipMatch;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleRegistryPort.RegistryCheckAnswer;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.RegistryCheckStatus;
import ai.motoria.listing.event.ListingEventProducer;
import ai.motoria.listing.repository.ListingRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Registry check after the publication is paid (add-publicacion-pagada). The job reads the pending listings, queries
 * the registry outside a transaction (fresh data is reused, otherwise one paid query) and applies the answer here, each
 * step in its own transaction. The seller is told the result: owner confirmed, or that the transfer must be finished.
 */
@ApplicationScoped
public class ListingRegistryCheckService {

    private static final Map<String, String> FIELD_NAMES = Map.of(
            ListingRegistryReconciler.BRAND, "marca",
            ListingRegistryReconciler.MODEL, "modelo",
            ListingRegistryReconciler.YEAR, "año",
            ListingRegistryReconciler.FUEL, "combustible");

    @Inject
    ListingRepository listingRepository;

    @Inject
    VehicleRegistryPort vehicleRegistryPort;

    @Inject
    ListingRegistryReconciler registryReconciler;

    @Inject
    NotificationPort notificationPort;

    @Inject
    ListingEventProducer listingEventProducer;

    @Inject
    ListingPublicationSettings settings;

    /** What the registry call needs, read in a short transaction. */
    public record Target(UUID listingId, UUID vehicleId, UUID sellerId) {
    }

    @Transactional
    public List<Target> pending(Instant now) {
        return listingRepository.pendingRegistryChecks(now.minus(settings.retryAfter()), settings.batch()).stream()
                .map(listing -> new Target(listing.getId(), listing.getVehicleId(), listing.getSellerId()))
                .toList();
    }

    /** One check, outside a transaction: the registry call never holds a database transaction open. */
    public void check(Target target) {
        RegistryCheckAnswer answer;
        try {
            answer = vehicleRegistryPort.checkForListing(target.vehicleId(), target.sellerId());
        } catch (RuntimeException exception) {
            Log.warnv("listing.registry-check.error listing={0} error={1}", target.listingId(),
                    exception.getClass().getSimpleName());
            answer = RegistryCheckAnswer.RETRY;
        }
        apply(target.listingId(), answer, Instant.now());
    }

    @Transactional
    public void apply(UUID listingId, RegistryCheckAnswer answer, Instant now) {
        Listing listing = listingRepository.findByIdOptional(listingId, LockModeType.PESSIMISTIC_WRITE).orElse(null);
        if (listing == null || listing.getRegistryCheckStatus() != RegistryCheckStatus.PENDING) {
            return;
        }
        switch (answer) {
            case DATA -> complete(listing, vehicleRegistryPort.findVehicle(listing.getVehicleId()).orElse(null), now);
            case WAITING -> listing.registryCheckPostponed(now);
            case RETRY -> {
                listing.registryCheckFailed(now, settings.maxAttempts());
                if (listing.getRegistryCheckStatus() == RegistryCheckStatus.UNAVAILABLE) {
                    notifyUnavailable(listing);
                }
            }
            case NO_DATA -> {
                listing.registryCheckWithoutData(now);
                notifyUnavailable(listing);
            }
        }
        Log.infov("listing.registry-check listing={0} answer={1} status={2}", listingId, answer,
                listing.getRegistryCheckStatus());
    }

    /**
     * The vehicle registry was approved later (the analyst, or a document): every active listing of the vehicle gets
     * the official data and its trust level; a listing whose paid check was waiting finishes it.
     */
    @Transactional
    public int vehicleVerified(UUID vehicleId) {
        VehicleSnapshot vehicle = vehicleRegistryPort.findVehicle(vehicleId).orElse(null);
        List<Listing> listings = listingRepository.listActiveByVehicle(vehicleId);
        Instant now = Instant.now();
        for (Listing listing : listings) {
            if (listing.getRegistryCheckStatus() == RegistryCheckStatus.PENDING
                    || listing.getRegistryCheckStatus() == RegistryCheckStatus.UNAVAILABLE) {
                complete(listing, vehicle, now);
            } else {
                registryReconciler.reconcile(listing, vehicle);
            }
        }
        return listings.size();
    }

    private void complete(Listing listing, VehicleSnapshot vehicle, Instant now) {
        ListingRegistryReconciler.Outcome outcome = registryReconciler.reconcile(listing, vehicle);
        if (!outcome.verified()) {
            listing.registryCheckPostponed(now);
            return;
        }
        listing.registryChecked(outcome.ownership(), outcome.corrections(), now);
        if (listing.getStatus() == ListingStatus.PUBLISHED) {
            listingEventProducer.listingUpdated(listing);
        }
        notifyChecked(listing, outcome);
    }

    private void notifyChecked(Listing listing, ListingRegistryReconciler.Outcome outcome) {
        String vehicle = describe(listing);
        String corrected = outcome.corrections().isEmpty() ? ""
                : " Corregimos " + outcome.corrections().stream().map(FIELD_NAMES::get)
                .collect(Collectors.joining(", ")) + " con el dato oficial del registro.";
        String title;
        String body;
        if (outcome.ownership() == OwnershipMatch.MATCH) {
            title = "Titularidad verificada: " + vehicle;
            body = "El Registro Nacional confirma que usted es el titular. Su anuncio muestra «Titularidad verificada»."
                    + corrected;
        } else if (outcome.ownership() == OwnershipMatch.MISMATCH) {
            title = "Usted no figura como titular de " + vehicle;
            body = "Su anuncio sigue adelante, pero según el Registro Nacional el vehículo está a nombre de otra persona."
                    + " Para venderlo debe completar el traspaso y actualizar el registro a su nombre (o que firme el"
                    + " titular). Cuando el registro esté a su nombre, su anuncio mostrará «Titularidad verificada»."
                    + corrected;
        } else {
            title = "No pudimos confirmar la titularidad de " + vehicle;
            body = "Su anuncio sigue adelante sin la marca «Titularidad verificada». Verifique su identidad en su perfil"
                    + " para que podamos compararla con el titular registral." + corrected;
        }
        notificationPort.notify(listing.getSellerId(), NotificationType.LISTING_REGISTRY_CHECKED, cut(title, 160),
                cut(body, 600), "/my-listings");
    }

    private void notifyUnavailable(Listing listing) {
        notificationPort.notify(listing.getSellerId(), NotificationType.LISTING_REGISTRY_CHECKED,
                cut("No pudimos consultar el Registro Nacional para " + describe(listing), 160),
                "Su anuncio sigue adelante con los datos que usted declaró, sin la marca «Titularidad verificada»."
                        + " Puede subir el informe registral en PDF para verificarlo.",
                "/my-listings");
    }

    private static String describe(Listing listing) {
        String text = Optional.ofNullable(listing.getBrand()).orElse("") + " "
                + Optional.ofNullable(listing.getModel()).orElse("") + " "
                + Optional.ofNullable(listing.getModelYear()).map(String::valueOf).orElse("");
        String clean = text.trim().replaceAll("\\s+", " ");
        return clean.isEmpty() ? "su vehículo" : clean;
    }

    private static String cut(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max - 1) + "…";
    }
}
