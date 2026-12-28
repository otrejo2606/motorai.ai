package ai.motoria.common.file;

import ai.motoria.common.exception.DependencyUnavailableException;
import org.eclipse.microprofile.config.ConfigProvider;

import java.time.Duration;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * Limits shared by {@link SafePdf} and {@link SafeImages}: how many large bitmaps (rendered PDF pages, decoded photos)
 * may exist at once in the whole process, and for how long a request waits for its turn. Read once from the
 * configuration ({@code motoria.files.*}) with safe defaults, so they also apply in plain unit tests and in the static
 * extractors of the inspection module.
 */
final class FileLimits {

    /** Error code when the process is already rendering or decoding as many files as allowed (HTTP 503). */
    static final String BUSY = "FILE_PROCESSING_BUSY";

    private FileLimits() {
    }

    static long longValue(String property, long defaultValue) {
        try {
            return ConfigProvider.getConfig().getOptionalValue(property, Long.class).orElse(defaultValue);
        } catch (RuntimeException exception) {
            return defaultValue;
        }
    }

    static Duration durationValue(String property, Duration defaultValue) {
        try {
            return ConfigProvider.getConfig().getOptionalValue(property, Duration.class).orElse(defaultValue);
        } catch (RuntimeException exception) {
            return defaultValue;
        }
    }

    /** A permit of {@code semaphore}, waiting at most {@code wait}; refuses with {@link #BUSY} when none frees up. */
    static Permit acquire(Semaphore semaphore, Duration wait) {
        boolean acquired;
        try {
            acquired = semaphore.tryAcquire(Math.max(0, wait.toMillis()), TimeUnit.MILLISECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            acquired = false;
        }
        if (!acquired) {
            throw new DependencyUnavailableException(BUSY, "Too many files are being processed; try again in a moment");
        }
        return semaphore::release;
    }

    /** Releases the permit when closed. */
    @FunctionalInterface
    interface Permit extends AutoCloseable {

        @Override
        void close();
    }
}
