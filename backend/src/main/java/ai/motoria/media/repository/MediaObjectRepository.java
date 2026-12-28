package ai.motoria.media.repository;

import ai.motoria.media.domain.MediaKind;
import ai.motoria.media.domain.MediaObject;
import ai.motoria.media.domain.MediaStatus;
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
public class MediaObjectRepository implements PanacheRepositoryBase<MediaObject, UUID> {

    private static final List<MediaKind> VEHICLE_PHOTO_KINDS = List.of(MediaKind.LISTING_PHOTO, MediaKind.INSPECTION_PHOTO);

    public List<MediaObject> listPageImages(UUID sourceMediaId) {
        return list("sourceMediaId", Sort.ascending("pageNumber"), sourceMediaId);
    }

    /**
     * Confirmed vehicle photos that share at least one perceptual hash band with the given bands (F2 design D5).
     * The exact Hamming distance is computed by the caller.
     */
    public List<MediaObject> findHashCandidates(UUID excludedMediaId, int[] bands, int limit) {
        return find("id <> :excluded and status = :status and kind in :kinds and perceptualHash is not null"
                        + " and (phashBand0 = :b0 or phashBand1 = :b1 or phashBand2 = :b2"
                        + " or phashBand3 = :b3 or phashBand4 = :b4 or phashBand5 = :b5)",
                Parameters.with("excluded", excludedMediaId)
                        .and("status", MediaStatus.CONFIRMED)
                        .and("kinds", VEHICLE_PHOTO_KINDS)
                        .and("b0", bands[0])
                        .and("b1", bands[1])
                        .and("b2", bands[2])
                        .and("b3", bands[3])
                        .and("b4", bands[4])
                        .and("b5", bands[5]))
                .page(0, limit)
                .list();
    }

    /**
     * Confirmed vehicle photos without perceptual hash (confirmed before F2) confirmed after the cursor, oldest first.
     */
    public List<MediaObject> listWithoutHash(Instant after, int limit) {
        return find("status = :status and kind in :kinds and perceptualHash is null and confirmedAt > :after",
                Sort.ascending("confirmedAt"),
                Parameters.with("status", MediaStatus.CONFIRMED).and("kinds", VEHICLE_PHOTO_KINDS).and("after", after))
                .page(0, limit)
                .list();
    }

    private static final String NOT_SANITIZED = "status = :status and kind = :kind and (captureMetadata is null"
            + " or (captureMetadata not like :sanitized and captureMetadata not like :failed))";
    private static final String NOT_SANITIZED_OR_FAILED = "status = :status and kind = :kind and (captureMetadata is null"
            + " or captureMetadata not like :sanitized)";
    private static final String SANITIZED_MARK = "%\"sanitized\":true%";
    private static final String FAILED_MARK = "%\"sanitizeFailed\":true%";

    /**
     * Confirmed photos of the given kind whose stored object is still the uploaded original (no "sanitized" mark in
     * capture_metadata) and that were not already tried without success, oldest first (security audit S2).
     */
    public List<MediaObject> listNotSanitized(MediaKind kind, int limit) {
        return find(NOT_SANITIZED, Sort.ascending("confirmedAt"),
                Parameters.with("status", MediaStatus.CONFIRMED).and("kind", kind)
                        .and("sanitized", SANITIZED_MARK).and("failed", FAILED_MARK))
                .page(0, limit)
                .list();
    }

    /** Photos still stored as uploaded, the ones that failed included. */
    public long countNotSanitized(MediaKind kind) {
        return count(NOT_SANITIZED_OR_FAILED,
                Parameters.with("status", MediaStatus.CONFIRMED).and("kind", kind).and("sanitized", SANITIZED_MARK));
    }
}
