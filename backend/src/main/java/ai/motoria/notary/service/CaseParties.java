package ai.motoria.notary.service;

import ai.motoria.common.exception.DependencyUnavailableException;
import ai.motoria.common.security.PersonalDataCipher;
import ai.motoria.notary.domain.TransferParty;
import ai.motoria.notary.domain.TransferPartyInvite;
import ai.motoria.notary.domain.TransferRequest;
import ai.motoria.notary.dto.TransferContactResponse;
import ai.motoria.notary.repository.TransferPartyInviteRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The parties of an external file (add-tramite-notarial-externo): what the notary declared of each one. The views and
 * the draft read it here instead of the profile of an account, because the party may not have entered the file yet.
 * <p>
 * Who sees it (Ley 8968): the notary sees what they declared while the party has not entered the file, and afterwards
 * only while that party's consent is in force, exactly as in a transfer born from a listing; the number in clear is
 * decrypted only for the notary; the backoffice and the parties get it masked.
 */
@ApplicationScoped
public class CaseParties {

    @Inject
    TransferPartyInviteRepository inviteRepository;

    @Inject
    PersonalDataCipher cipher;

    public Optional<TransferPartyInvite> declared(TransferRequest transfer, TransferParty party) {
        return transfer.isExternal() ? inviteRepository.findByParty(transfer.getId(), party) : Optional.empty();
    }

    /** The notary may read the declared data: the party has not entered yet, or their consent is in force. */
    public static boolean visibleToNotary(TransferRequest transfer, TransferParty party, String consentVersion) {
        return transfer.partyUserId(party) == null || transfer.hasConsent(party, consentVersion);
    }

    /**
     * Only for the notary of the file and for the draft of the deed; never logged. A number that cannot be decrypted
     * (a seeded demo row, a database restored without its key) is shown masked instead of failing the whole file: the
     * notary sees that it is incomplete and types it again in the draft.
     */
    public String idNumber(TransferPartyInvite invite) {
        try {
            return cipher.decrypt(invite.getIdNumberEncrypted());
        } catch (DependencyUnavailableException unreadable) {
            Log.warnv("notary.invite.id-unreadable invite={0} code={1}", invite.getId(), unreadable.getCode());
            return CaseViews.masked(invite.getIdNumberLast4());
        }
    }

    public static TransferContactResponse contact(TransferPartyInvite invite) {
        return new TransferContactResponse(invite.getFullName(), invite.getPhone(), invite.getEmail());
    }

    /** «Toyota Corolla 2018» for a file without a listing. */
    public static String vehicleTitle(TransferRequest transfer) {
        return Stream.of(transfer.getExternalBrand(), transfer.getExternalModel(),
                        transfer.getExternalYear() == null ? null : String.valueOf(transfer.getExternalYear()))
                .filter(value -> value != null && !value.isBlank())
                .collect(Collectors.joining(" "));
    }

    /**
     * A cancelled file forgets the people who never entered it: they did not consent to anything, so what the notary
     * declared of them is deleted (data minimisation, Ley 8968). Linked parties stay until the retention ends.
     */
    public int forgetUnlinked(TransferRequest transfer) {
        if (!transfer.isExternal()) {
            return 0;
        }
        int forgotten = 0;
        for (TransferPartyInvite invite : inviteRepository.listByTransfer(transfer.getId())) {
            if (!invite.isLinked()) {
                inviteRepository.delete(invite);
                forgotten++;
            }
        }
        return forgotten;
    }
}
