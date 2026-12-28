package ai.motoria.media.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.media.domain.MediaKind;
import ai.motoria.media.domain.MediaObject;
import ai.motoria.media.integration.ObjectStoragePort;
import ai.motoria.media.repository.MediaObjectRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.List;

/**
 * Re-encodes the quote-request photos confirmed before the upload did it (security audit S2): the stored object is
 * replaced, under the same key, by the JPEG without EXIF/GPS that partners read from then on. Idempotent: a photo
 * already re-encoded carries {@code "sanitized":true} in its capture metadata and is skipped; one that cannot be read
 * is marked {@code "sanitizeFailed":true} so it does not block the next batch, and still counts as pending.
 */
@ApplicationScoped
public class ServicePhotoSanitizer {

    static final String READ_PURPOSE = "SANITIZE_METADATA";
    static final int MAX_BATCH = 200;
    static final String FAILED_FLAG = "sanitizeFailed";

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

    @Inject
    ObjectMapper objectMapper;

    /**
     * @param limit photos of this run, between 1 and {@value #MAX_BATCH}
     */
    @Audited
    @Transactional
    public Result sanitizePending(int limit) {
        int batch = Math.max(1, Math.min(limit, MAX_BATCH));
        List<MediaObject> pending = mediaObjectRepository.listNotSanitized(MediaKind.SERVICE_PHOTO, batch);
        int sanitized = 0;
        int failed = 0;
        for (MediaObject media : pending) {
            if (sanitize(media)) {
                sanitized++;
            } else {
                failed++;
            }
        }
        mediaObjectRepository.flush();
        return new Result(sanitized, failed, mediaObjectRepository.countNotSanitized(MediaKind.SERVICE_PHOTO));
    }

    private boolean sanitize(MediaObject media) {
        try {
            byte[] content = objectStorage.read(media.getStorageKey(), mediaPolicy.maxSize(media.getKind()));
            mediaAccessService.logAccess(media.getId(), READ_PURPOSE);
            ImageSanitizer.DecodedImage decoded = imageSanitizer.decode(content, media.getContentType());
            byte[] clean = imageSanitizer.encodeJpeg(decoded.image());
            // Same key: a run interrupted after this write finds a clean JPEG the next time and encodes it again.
            objectStorage.putPrivate(media.getStorageKey(), clean, MediaPolicy.JPEG);
            media.replaceStoredContent(MediaPolicy.JPEG, clean.length, MediaUploadService.sha256(clean),
                    MediaUploadService.captureMetadata(objectMapper, decoded.exif(), true));
            return true;
        } catch (RuntimeException exception) {
            Log.warnv("Service photo {0} could not be re-encoded without metadata: {1}", media.getId(),
                    exception.getClass().getSimpleName());
            media.annotateCaptureMetadata(withFailureMark(media.getCaptureMetadata()));
            return false;
        }
    }

    private String withFailureMark(String captureMetadata) {
        ObjectNode node = objectMapper.createObjectNode();
        if (captureMetadata != null) {
            try {
                if (objectMapper.readTree(captureMetadata) instanceof ObjectNode existing) {
                    node = existing;
                }
            } catch (JsonProcessingException ignored) {
                // Unreadable metadata is replaced by the mark alone.
            }
        }
        node.put(FAILED_FLAG, true);
        return node.toString();
    }

    /**
     * @param sanitized photos re-encoded in this run
     * @param failed    photos of this run that could not be read or decoded (marked, not retried)
     * @param remaining photos still stored as uploaded after this run, the failed ones included
     */
    public record Result(int sanitized, int failed, long remaining) {
    }
}
