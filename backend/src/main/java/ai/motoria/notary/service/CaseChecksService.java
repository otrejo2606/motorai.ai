package ai.motoria.notary.service;

import ai.motoria.common.port.UserIdentityPort;
import ai.motoria.common.port.UserIdentitySnapshot;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.notary.domain.CheckKind;
import ai.motoria.notary.domain.CheckStatus;
import ai.motoria.notary.domain.TransferCheck;
import ai.motoria.notary.domain.TransferRequest;
import ai.motoria.notary.repository.TransferCheckRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Checks of the file (add-modulo-notarios D4). Automatic with what Motoria knows: identity level of each party (user
 * module) and liens and VIN of the Registro (vehicle module). Marchamo, fines, TIVE and the payment of the price have no
 * source yet: they stay PENDING until the notary checks them by hand, with a note and optionally a document.
 */
@ApplicationScoped
public class CaseChecksService {

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("d MMM HH:mm", Locale.forLanguageTag("es-CR"))
            .withZone(ZoneId.of("America/Costa_Rica"));

    @Inject
    TransferCheckRepository checkRepository;

    @Inject
    UserIdentityPort userIdentityPort;

    @Inject
    VehicleRegistryPort vehicleRegistryPort;

    /** Creates the missing checks and refreshes the automatic ones; never overwrites a manual check. */
    public List<TransferCheck> refresh(TransferRequest transfer) {
        Map<CheckKind, TransferCheck> byKind = new EnumMap<>(CheckKind.class);
        checkRepository.listByTransfer(transfer.getId()).forEach(check -> byKind.put(check.getKind(), check));
        for (CheckKind kind : CheckKind.values()) {
            byKind.computeIfAbsent(kind, missing -> {
                TransferCheck check = TransferCheck.pending(transfer.getId(), missing);
                checkRepository.persist(check);
                return check;
            });
        }
        Instant now = Instant.now();
        identity(byKind.get(CheckKind.SELLER_IDENTITY), transfer.getSellerId(), now);
        identity(byKind.get(CheckKind.BUYER_IDENTITY), transfer.getBuyerId(), now);
        // add-tramite-notarial-externo: a vehicle that is not in Motoria has nothing to check automatically; liens and
        // VIN stay pending until the notary checks them by hand.
        Optional<VehicleSnapshot> vehicle = transfer.getVehicleId() == null ? Optional.empty()
                : vehicleRegistryPort.findVehicle(transfer.getVehicleId());
        vehicle.ifPresent(found -> {
            if (found.isRegistryVerified()) {
                String when = found.registryCheckedAt() == null ? "" : "Registro, " + WHEN.format(found.registryCheckedAt());
                byKind.get(CheckKind.LIENS).recordAuto(found.transferBlocked() ? CheckStatus.WARNING : CheckStatus.OK,
                        found.transferBlocked() ? "Con gravámenes o anotaciones: " + nz(found.transferBlockReason())
                                : "Sin gravámenes. " + when, now);
                found.attribute("VIN").ifPresent(vin -> byKind.get(CheckKind.VIN).recordAuto(CheckStatus.PENDING,
                        "VIN del Registro: " + vin + ". Cotéjelo con el vehículo o la inspección.", now));
            }
        });
        return List.copyOf(byKind.values());
    }

    private void identity(TransferCheck check, UUID userId, Instant now) {
        if (userId == null) {
            check.recordAuto(CheckStatus.PENDING, "La parte aún no entra al expediente: cotejar la cédula", now);
            return;
        }
        Optional<UserIdentitySnapshot> identity = userIdentityPort.findIdentity(userId);
        boolean verified = identity.map(found -> found.identityRank() >= 2).orElse(false);
        check.recordAuto(verified ? CheckStatus.OK : CheckStatus.PENDING,
                verified ? "Identidad verificada en Motoria" : "Identidad sin verificar: cotejar la cédula", now);
    }

    public TransferCheck manual(TransferRequest transfer, CheckKind kind, CheckStatus status, String detail,
                                UUID evidenceDocumentId, String actor) {
        TransferCheck check = refresh(transfer).stream().filter(found -> found.getKind() == kind).findFirst()
                .orElseThrow();
        check.recordManual(status, detail, evidenceDocumentId, actor, Instant.now());
        return check;
    }

    private static String nz(String value) {
        return value == null ? "ver certificación" : value;
    }
}
