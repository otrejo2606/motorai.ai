package ai.motoria.vehicle.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.DependencyUnavailableException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.common.security.IdNumberHasher;
import ai.motoria.vehicle.domain.RegistryLookupPurpose;
import ai.motoria.vehicle.domain.RegistryLookupStatus;
import ai.motoria.vehicle.domain.VehicleStatus;
import ai.motoria.vehicle.dto.RegistryLookupResponse;
import ai.motoria.vehicle.exception.VehicleErrorCodes;
import ai.motoria.vehicle.integration.CredidPlateClass;
import ai.motoria.vehicle.integration.VehicleRegistryLookupPort;
import ai.motoria.vehicle.integration.VehicleRegistryRecord;
import ai.motoria.vehicle.integration.VehicleRegistryUnavailableException;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.UUID;

/**
 * Registry lookup by plate (Credid), first option of the seller flow; the registry PDF stays as the fallback.
 * No transaction surrounds the call to the provider (prepare and apply run in their own transactions). A failure of
 * the registry never becomes an HTTP error: the result says why and the vehicle stays as it was.
 * The plate and the owner identity number are never logged; the owner number is hashed before anything is stored.
 */
@ApplicationScoped
public class VehicleRegistryLookupService {

    @Inject
    VehicleRegistryLookupApplier applier;

    @Inject
    VehicleRegistryLookupPort registryLookupPort;

    @Inject
    IdNumberHasher idNumberHasher;

    @Inject
    VehicleService vehicleService;

    @Inject
    CurrentUser currentUser;

    @Inject
    VehicleRegistrySettings settings;

    /**
     * Seller lookup: reuses fresh registry data, otherwise queries the registry and applies the answer.
     */
    @Audited
    public RegistryLookupResponse lookup(UUID vehicleId) {
        // add-publicacion-pagada: with a publication fee the registry is queried after the payment, never before;
        // fresh registry data (or a verified document) is still shown, it costs nothing.
        UUID requester = currentUser.id();
        // Only a claimant or seller of the vehicle (or the backoffice) may spend a registry query on it; anyone else
        // gets 404. Fresh data produced by someone else is not reused for the caller (P1/R1): their own query runs.
        boolean notOwnData = vehicleService.requireAccessForLookup(vehicleId);
        RegistryLookupResult result = run(vehicleId, requester, RegistryLookupPurpose.SELLER_LOOKUP, notOwnData,
                settings.publicationPaid());
        return new RegistryLookupResponse(result.status(), result.errorCode(), result.anomalies(),
                vehicleService.getForCaller(vehicleId));
    }

    /**
     * Hook for the transfer (F5, not built yet): ignores the 90 day reuse and queries the registry again, before signing
     * (TRANSFER_BEFORE) and after the sale to record the new owner (TRANSFER_AFTER). Must be called outside a
     * transaction, like {@link #lookup(UUID)}. Seizures, annotations and collisions are not reported by Credid: the
     * transfer must also require them from a fresh registry report.
     */
    public RegistryLookupResult refreshForTransfer(UUID vehicleId, RegistryLookupPurpose purpose) {
        if (purpose != RegistryLookupPurpose.TRANSFER_BEFORE && purpose != RegistryLookupPurpose.TRANSFER_AFTER) {
            throw new IllegalArgumentException("Only transfer purposes refresh the registry data");
        }
        return run(vehicleId, null, purpose, true);
    }

    /**
     * Registry check of a listing whose publication was paid (add-publicacion-pagada), outside a transaction: fresh
     * data is reused, otherwise the registry is queried once.
     */
    public VehicleRegistryPort.RegistryCheckAnswer checkForPaidListing(UUID vehicleId, UUID sellerId) {
        return check(vehicleId, sellerId, RegistryLookupPurpose.LISTING_PAID);
    }

    /** Check asked by an operator for a verification order (add-orden-verificacion). */
    public VehicleRegistryPort.RegistryCheckAnswer checkForAnalyst(UUID vehicleId, UUID operatorId) {
        return check(vehicleId, operatorId, RegistryLookupPurpose.ANALYST);
    }

    private VehicleRegistryPort.RegistryCheckAnswer check(UUID vehicleId, UUID requester, RegistryLookupPurpose purpose) {
        RegistryLookupResult result;
        try {
            result = run(vehicleId, requester, purpose, false);
        } catch (InvalidStateException exception) {
            // The registry data of the vehicle waits for the analyst; the listing is reconciled when it is approved.
            return VehicleRegistryPort.RegistryCheckAnswer.WAITING;
        }
        return switch (result.status()) {
            case FOUND, REUSED -> vehicleService.get(vehicleId).status() == VehicleStatus.REGISTRY_VERIFIED
                    ? VehicleRegistryPort.RegistryCheckAnswer.DATA
                    : VehicleRegistryPort.RegistryCheckAnswer.WAITING;
            case UNAVAILABLE, QUOTA_EXHAUSTED -> VehicleRegistryPort.RegistryCheckAnswer.RETRY;
            case NOT_FOUND, NOT_CONFIGURED, DEFERRED -> VehicleRegistryPort.RegistryCheckAnswer.NO_DATA;
        };
    }

    RegistryLookupResult run(UUID vehicleId, UUID requester, RegistryLookupPurpose purpose, boolean force) {
        return run(vehicleId, requester, purpose, force, false);
    }

    RegistryLookupResult run(UUID vehicleId, UUID requester, RegistryLookupPurpose purpose, boolean force,
                             boolean deferPaidCall) {
        String provider = registryLookupPort.providerName();
        VehicleRegistryLookupApplier.Prepared prepared = applier.prepare(vehicleId, requester, purpose, force, provider);
        if (!prepared.callsProvider()) {
            return prepared.result();
        }
        if (deferPaidCall) {
            return RegistryLookupResult.of(RegistryLookupStatus.DEFERRED);
        }
        String plateClass = CredidPlateClass.of(prepared.plate()).plateClass();
        VehicleRegistryRecord record;
        try {
            record = registryLookupPort.lookup(prepared.plate());
        } catch (VehicleRegistryUnavailableException exception) {
            Log.warnv("Vehicle registry lookup failed for vehicle {0}: {1}", vehicleId, exception.getCode());
            return applier.recordFailure(vehicleId, provider, plateClass, purpose, requester, exception.getCode());
        } catch (RuntimeException exception) {
            Log.warnv("Vehicle registry lookup failed for vehicle {0}: {1}", vehicleId, exception.getClass().getSimpleName());
            return applier.recordFailure(vehicleId, provider, plateClass, purpose, requester,
                    VehicleErrorCodes.VEHICLE_REGISTRY_UNAVAILABLE);
        }
        return applier.apply(vehicleId, provider, plateClass, purpose, requester, record, hashOwner(vehicleId, record));
    }

    /**
     * Keyed hash of the owner identity number. Without the hash key the value is dropped and the case goes to the
     * analyst (OWNER_ID_HASH is required), as in the document flow.
     */
    private String hashOwner(UUID vehicleId, VehicleRegistryRecord record) {
        if (!record.found() || record.ownerIdNumber() == null) {
            return null;
        }
        try {
            return idNumberHasher.hash(record.ownerIdNumber());
        } catch (DependencyUnavailableException exception) {
            Log.warnv("Registry owner of vehicle {0} not hashed: {1}", vehicleId, exception.getCode());
            return null;
        }
    }
}
