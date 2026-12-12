package ai.motoria.media.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class S3PresignEndpointTest {

    private static S3ObjectStorageAdapter adapter(String endpoint, String presign) {
        return new S3ObjectStorageAdapter("us-east-1", Optional.of("b"), Optional.of("p"), Optional.ofNullable(endpoint),
                Optional.ofNullable(presign), true, Optional.empty());
    }

    @Test
    void presignedUrlsUseTheirOwnEndpointWhenConfigured() {
        assertEquals(Optional.of("http://localhost:9000"), adapter("http://minio:9000", "http://localhost:9000").presignEndpoint());
    }

    @Test
    void presignedUrlsFallBackToTheEndpoint() {
        assertEquals(Optional.of("http://minio:9000"), adapter("http://minio:9000", " ").presignEndpoint());
        assertEquals(Optional.empty(), adapter(null, null).presignEndpoint());
    }
}
