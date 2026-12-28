package ai.motoria.common.port;

/**
 * Implemented by {@code notification} (add-tramite-notarial-externo): an e-mail to a person who may not have an account
 * in Motoria yet, so it cannot go through {@link NotificationPort} (which writes to the inbox of a user). It is sent
 * only after the caller's transaction commits. The address and the link are never written to logs.
 * <p>
 * There is no WhatsApp here: Motoria writes by WhatsApp only to numbers that gave their consent to it
 * ({@link WhatsAppNoticePort}), and an invited person has not.
 */
public interface ExternalInvitationPort {

    /**
     * @param title     plain Spanish text (subject and heading)
     * @param body      plain Spanish text in «usted»
     * @param linkLabel text of the button
     * @param linkPath  portal path starting with "/" (it may carry a fragment); never an external address
     * @return false when e-mails are off or the address or the path is not usable (nothing will be sent)
     */
    boolean sendEmail(String email, String title, String body, String linkLabel, String linkPath);
}
