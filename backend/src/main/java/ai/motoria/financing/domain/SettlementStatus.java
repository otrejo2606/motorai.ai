package ai.motoria.financing.domain;

/** A monthly settlement is issued (and sent to OmniaBrain) and later marked reconciled by the backoffice. */
public enum SettlementStatus {
    ISSUED,
    RECONCILED
}
