package ai.motoria.exchangerate.domain;

/** What started a load from the BCCR: the daily schedule, the catch-up after start, or «Cargar ahora». */
public enum LoadTrigger {
    SCHEDULE,
    CATCH_UP,
    MANUAL
}
