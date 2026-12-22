/**
 * «Informe Motoria» of a vehicle (add-informe-vehiculo): one report that COMPOSES what the other modules already know
 * (registry, listings, inspections, TIVE card, fair price) plus the VIN decoding and the factory recalls of the NHTSA.
 * Every section says its source, its date and whether it is DISPONIBLE, SIN_DATOS or NO_CONSULTADO; the report never
 * states that a vehicle had no accidents.
 */
package ai.motoria.vehiclereport;
