package ai.motoria.omniabrain.domain;

/** Who recorded the last contract change: a signed webhook, an operator (manual mode) or the demo simulator. */
public enum ContractSource {
    OMNIABRAIN,
    MANUAL,
    SIMULATOR
}
