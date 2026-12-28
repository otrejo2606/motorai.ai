package ai.motoria.coverage.domain;

/** Remunerable events of an agreement (design D5). The first four are contacts; CLOSING and RENEWAL are percentages. */
public enum RuleEvent {
    BASIC_CONTACT,
    QUALIFIED_CONTACT,
    TRUST_VERIFIED_CONTACT,
    COMPLETE_APPLICATION,
    CLOSING,
    RENEWAL;

    public boolean isContact() {
        return this != CLOSING && this != RENEWAL;
    }
}
