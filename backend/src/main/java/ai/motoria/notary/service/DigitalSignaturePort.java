package ai.motoria.notary.service;

import java.util.List;
import java.util.UUID;

/**
 * Certified digital signature of the deed (add-modulo-notarios D6): GAUDI Móvil of the Banco Central de Costa Rica.
 * Motoria has NO agreement with the BCCR yet and the Dirección Nacional de Notariado has not confirmed which acts may be
 * granted remotely with a digital signature, so this port has no real implementation: {@link Disabled} is the default
 * and {@link Fake} exists only for tests and demos. The BCCR API is deliberately not modelled here.
 */
public interface DigitalSignaturePort {

    boolean available();

    /**
     * Asks the signers to sign the document.
     *
     * @return an opaque reference of the request at the provider
     */
    String requestSignature(UUID transferId, String documentSha256, List<UUID> signers);

    /** Default: nothing is sent anywhere. */
    final class Disabled implements DigitalSignaturePort {
        @Override
        public boolean available() {
            return false;
        }

        @Override
        public String requestSignature(UUID transferId, String documentSha256, List<UUID> signers) {
            throw new IllegalStateException("Digital signature is disabled");
        }
    }

    /** For tests and demos: accepts the request and returns a fake reference; signs nothing. */
    final class Fake implements DigitalSignaturePort {
        @Override
        public boolean available() {
            return true;
        }

        @Override
        public String requestSignature(UUID transferId, String documentSha256, List<UUID> signers) {
            return "fake-" + transferId + "-" + documentSha256.substring(0, 8);
        }
    }
}
