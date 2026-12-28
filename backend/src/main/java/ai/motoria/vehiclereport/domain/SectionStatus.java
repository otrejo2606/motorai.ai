package ai.motoria.vehiclereport.domain;

/**
 * State of a section (or of one datum) of the «Informe Motoria». The names are the ones the product uses:
 * DISPONIBLE (the source answered with data), SIN_DATOS (the source was asked, or Motoria looked, and there is nothing
 * to show) and NO_CONSULTADO (the source was not asked: it does not exist, is not contracted, is turned off or could
 * not answer). SIN_DATOS never means «nothing happened to the vehicle».
 */
public enum SectionStatus {
    DISPONIBLE,
    SIN_DATOS,
    NO_CONSULTADO
}
