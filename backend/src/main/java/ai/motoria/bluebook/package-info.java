/**
 * «Guía de precios» de Motoria (add-bluebook): reference prices of used vehicles in Costa Rica built ONLY with the
 * system's own data. A daily job keeps a snapshot of the market per make, model, year and category; the public API
 * answers aggregates (average, median, p10 to p90 range, typical mileage, trend) and never a figure below the minimum
 * sample. No listing id, plate, seller nor fiscal value ever leaves this module.
 */
package ai.motoria.bluebook;
