package ai.motoria.coverage.domain;

/**
 * Motorhomes (design D12): the buyer says whether the warranty covers the chassis and engine only, or also the living
 * area. It is data for the provider's quote; the provider decides what it accepts.
 */
public enum RvScope {
    CHASSIS_ENGINE,
    CHASSIS_ENGINE_AND_LIVING_AREA
}
