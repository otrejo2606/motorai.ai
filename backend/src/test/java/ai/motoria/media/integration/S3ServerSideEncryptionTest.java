package ai.motoria.media.integration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class S3ServerSideEncryptionTest {

    @BeforeEach
    void credentials() {
        System.setProperty("aws.accessKeyId", "test-access");
        System.setProperty("aws.secretAccessKey", "test-secret");
    }

    @AfterEach
    void clear() {
        System.clearProperty("aws.accessKeyId");
        System.clearProperty("aws.secretAccessKey");
    }

    private static S3ObjectStorageAdapter adapter(String sse) {
        S3ObjectStorageAdapter adapter = new S3ObjectStorageAdapter("us-east-1", Optional.of("b"), Optional.of("p"),
                Optional.of("http://localhost:9000"), Optional.empty(), true, Optional.empty());
        adapter.serverSideEncryption = Optional.ofNullable(sse);
        return adapter;
    }

    @Test
    void presignedUploadSignsTheEncryptionHeaderAndTellsTheClient() {
        PresignedUrl url = adapter("AES256").presignUpload("k/1.jpg", "image/jpeg", 10, Duration.ofMinutes(5));
        assertEquals(Map.of("x-amz-server-side-encryption", "AES256"), url.headers());
        assertTrue(url.url().contains("x-amz-server-side-encryption"), url.url());
    }

    @Test
    void withoutEncryptionThereAreNoExtraHeaders() {
        PresignedUrl url = adapter("").presignUpload("k/1.jpg", "image/jpeg", 10, Duration.ofMinutes(5));
        assertEquals(Map.of(), url.headers());
        assertFalse(url.url().contains("x-amz-server-side-encryption"));
    }

    @Test
    void onlyAes256IsAccepted() {
        assertThrows(IllegalStateException.class, () -> adapter("aws:kms").sse());
    }
}
