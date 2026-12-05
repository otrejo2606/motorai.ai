package ai.motoria.media.service;

import ai.motoria.common.exception.MotoriaException;
import ai.motoria.common.port.SimilarPhoto;
import ai.motoria.media.domain.MediaObject;
import ai.motoria.media.integration.ObjectStoragePort;
import ai.motoria.media.repository.MediaObjectRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Perceptual hash of vehicle photos (F2 design D5): lazy computation for photos confirmed before F2 and lookup of
 * similar photos by bands. Each computation runs in its own transaction so a broken image never rolls back the
 * caller's work.
 */
@ApplicationScoped
public class PerceptualHashService {

    static final String READ_PURPOSE = "PERCEPTUAL_HASH";
    private static final int CANDIDATE_LIMIT = 500;

    @Inject
    MediaObjectRepository mediaObjectRepository;

    @Inject
    ObjectStoragePort objectStorage;

    @Inject
    ImageSanitizer imageSanitizer;

    @Inject
    MediaPolicy mediaPolicy;

    @Inject
    MediaAccessService mediaAccessService;

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public Optional<Long> ensureHash(UUID mediaId) {
        Optional<MediaObject> found = mediaObjectRepository.findByIdOptional(mediaId)
                .filter(MediaObject::isConfirmed)
                .filter(media -> media.getKind().isVehiclePhoto());
        if (found.isEmpty()) {
            return Optional.empty();
        }
        MediaObject media = found.get();
        if (media.getPerceptualHash() != null) {
            return Optional.of(media.getPerceptualHash());
        }
        return compute(media);
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public List<SimilarPhoto> findSimilar(UUID mediaId, long hash, int maxDistance, int limit) {
        int[] bands = PerceptualHash.bands(hash);
        return mediaObjectRepository.findHashCandidates(mediaId, bands, CANDIDATE_LIMIT).stream()
                .map(candidate -> new SimilarPhoto(candidate.getId(), candidate.getOwnerId(), candidate.getKind().name(),
                        PerceptualHash.distance(hash, candidate.getPerceptualHash())))
                .filter(similar -> similar.distance() <= maxDistance)
                .sorted(Comparator.comparingInt(SimilarPhoto::distance))
                .limit(Math.max(1, limit))
                .toList();
    }

    /**
     * Backfill of photos confirmed before F2, oldest first after {@code after}. Photos that cannot be decoded keep a
     * null hash; the cursor moves past them so they never block the batch.
     *
     * @return confirmation time of the last photo of the batch, empty when there is nothing left
     */
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public Optional<Instant> backfill(Instant after, int batchSize) {
        List<MediaObject> pending = mediaObjectRepository.listWithoutHash(after, batchSize);
        Instant cursor = null;
        for (MediaObject media : pending) {
            compute(media);
            cursor = media.getConfirmedAt();
        }
        return Optional.ofNullable(cursor);
    }

    private Optional<Long> compute(MediaObject media) {
        if (!mediaPolicy.isDecodableImage(media.getContentType())) {
            return Optional.empty();
        }
        try {
            byte[] content = objectStorage.read(media.getStorageKey(), mediaPolicy.maxSize(media.getKind()));
            mediaAccessService.logAccess(media.getId(), READ_PURPOSE);
            ImageSanitizer.DecodedImage decoded = imageSanitizer.decode(content, media.getContentType());
            long hash = PerceptualHash.dHash(decoded.image());
            media.assignPerceptualHash(hash, PerceptualHash.bands(hash));
            return Optional.of(hash);
        } catch (MotoriaException | IllegalStateException exception) {
            Log.warnv("Perceptual hash not computed for media {0}: {1}", media.getId(), exception.getMessage());
            return Optional.empty();
        }
    }
}
