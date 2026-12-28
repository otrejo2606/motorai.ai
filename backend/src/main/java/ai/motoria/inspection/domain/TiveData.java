package ai.motoria.inspection.domain;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * Data of a TIVE card of DEKRA (Revisión Técnica Vehicular of Costa Rica), as read from the file or as corrected and
 * confirmed by the analyst (add-lectura-tive-dekra, design D2). Every field may be null when it was not read. The card
 * never carries the owner's name.
 *
 * @param cardNumber           number of the TIVE ("No"), e.g. 001-DDMMAAAA-NNNNNNN
 * @param plate                matrícula, upper case without spaces or hyphens
 * @param vin                  17 characters without I, O or Q
 * @param style                estilo (the commercial model name, e.g. RAV4)
 * @param model                modelo (the version, e.g. LE)
 * @param inspectionDate       fecha de inspección
 * @param reinspectionDeadline fecha máxima de reinspección; empty on a favorable card
 * @param validUntil           válida hasta (month and year)
 * @param resultText           resultado de la revisión as printed ("Favorable con defectos leve")
 * @param serviceType          tipo de servicio ("ITV Periódica", "Reinspección")
 * @param station              CIVE (inspection station)
 */
public record TiveData(
        String cardNumber,
        String plate,
        String vin,
        String brand,
        String style,
        String model,
        Integer modelYear,
        Integer previousOdometerKm,
        Integer odometerKm,
        LocalDate inspectionDate,
        LocalDate reinspectionDeadline,
        YearMonth validUntil,
        List<Defect> defects,
        List<Measurement> measurements,
        String resultText,
        String serviceType,
        String station) {

    public TiveData {
        defects = defects == null ? List.of() : List.copyOf(defects);
        measurements = measurements == null ? List.of() : List.copyOf(measurements);
    }

    /**
     * @param code        point of the inspection manual (e.g. 8.3)
     * @param group       group of the manual (e.g. Llantas)
     * @param description detail as printed (e.g. "(8.3.4) Desgaste anormal en la banda de rodadura - 2º Eje")
     */
    public record Defect(String code, String group, String description, TiveRating rating) {
    }

    /**
     * @param kind  OPACITY, SUSPENSION, ALIGNMENT, BRAKES or OTHER
     * @param value values as printed (e.g. "OPACIDAD=0,35k[m-1]")
     */
    public record Measurement(String kind, String value) {
    }

    /** Most severe rating of the card; null without defects. */
    public TiveRating worstRating() {
        TiveRating worst = null;
        for (Defect defect : defects) {
            if (defect.rating() != null && (worst == null || defect.rating().ordinal() > worst.ordinal())) {
                worst = defect.rating();
            }
        }
        return worst;
    }
}
