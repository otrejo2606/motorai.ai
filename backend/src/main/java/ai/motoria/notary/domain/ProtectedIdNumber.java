package ai.motoria.notary.domain;

import java.util.Objects;

/**
 * Identity number of the notary as it is stored: encrypted (AES-GCM), keyed hash (HMAC, to compare with the verified
 * profile and to detect a change) and the last 4 digits. The number in clear never reaches the entity.
 */
public record ProtectedIdNumber(String encrypted, String hash, String last4) {

    public ProtectedIdNumber {
        Objects.requireNonNull(encrypted);
        Objects.requireNonNull(hash);
        Objects.requireNonNull(last4);
    }
}
