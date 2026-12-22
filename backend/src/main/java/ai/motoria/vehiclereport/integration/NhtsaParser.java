package ai.motoria.vehiclereport.integration;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Reading of the two public NHTSA answers (shapes taken from real answers, see the fixtures of the tests):
 * <ul>
 *     <li>vPIC {@code DecodeVinValues/{vin}?format=json}: {@code {"Count":1,"Results":[{"Make":"HONDA","Model":"Accord",
 *     "ModelYear":"2003","ErrorCode":"0","ErrorText":"0 - VIN decoded clean...", ...}]}}, every value a string, empty
 *     or "Not Applicable" when vPIC has nothing;</li>
 *     <li>{@code api.nhtsa.gov/recalls/recallsByVehicle?make=&model=&modelYear=}: {@code {"Count":24,"results":[{
 *     "NHTSACampaignNumber":"19V182000","ReportReceivedDate":"06/03/2019" (day/month/year),"Component":"...","Summary":"...",
 *     "Consequence":"...","Remedy":"...","parkIt":false,"parkOutSide":false, ...}]}}; an unknown model answers
 *     HTTP 400 with {@code {"Count":0,"results":[]}}.</li>
 * </ul>
 * Everything is read leniently and cut to a sensible length: the answers are third-party text.
 */
public final class NhtsaParser {

    static final int MAX_RECALLS = 60;
    static final int MAX_SHORT = 160;
    static final int MAX_LONG = 2000;
    /**
     * ReportReceivedDate comes as day/month/year: the real answers carry "27/06/2019", and campaign 19V182000 (filed in
     * March 2019) carries "06/03/2019".
     */
    private static final DateTimeFormatter REPORT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private NhtsaParser() {
    }

    /**
     * @return the decoded vehicle, or null when vPIC has not even the make for this VIN
     */
    public static VinData.Decoded decoded(JsonNode root) {
        if (root == null) {
            return null;
        }
        JsonNode results = root.path("Results");
        JsonNode result = results.isArray() ? results.path(0) : results;
        if (!result.isObject()) {
            return null;
        }
        String make = text(result, "Make", MAX_SHORT);
        if (make == null) {
            return null;
        }
        return new VinData.Decoded(make, text(result, "Model", MAX_SHORT), year(text(result, "ModelYear", 10)),
                text(result, "Manufacturer", MAX_SHORT), text(result, "VehicleType", MAX_SHORT),
                text(result, "BodyClass", MAX_SHORT), text(result, "Trim", MAX_SHORT),
                text(result, "Series", MAX_SHORT), text(result, "PlantCountry", MAX_SHORT),
                text(result, "PlantCity", MAX_SHORT), text(result, "FuelTypePrimary", MAX_SHORT),
                liters(text(result, "DisplacementL", 20)), text(result, "EngineCylinders", 10),
                text(result, "EngineModel", MAX_SHORT), text(result, "TransmissionStyle", MAX_SHORT),
                text(result, "DriveType", MAX_SHORT), text(result, "Doors", 10), notes(result));
    }

    /**
     * @return the campaigns of the answer (empty when it has none), or null when the answer is not the expected shape
     */
    public static List<VinData.Recall> recalls(JsonNode root) {
        if (root == null || !root.isObject()) {
            return null;
        }
        JsonNode results = root.path("results");
        if (!results.isArray()) {
            return root.path("Count").asInt(-1) == 0 ? List.of() : null;
        }
        List<VinData.Recall> recalls = new ArrayList<>();
        for (JsonNode item : results) {
            if (!item.isObject() || recalls.size() == MAX_RECALLS) {
                continue;
            }
            String campaign = text(item, "NHTSACampaignNumber", 40);
            if (campaign == null) {
                continue;
            }
            recalls.add(new VinData.Recall(campaign, date(text(item, "ReportReceivedDate", 20)),
                    text(item, "Component", 300), text(item, "Summary", MAX_LONG),
                    text(item, "Consequence", MAX_LONG), text(item, "Remedy", MAX_LONG),
                    text(item, "Manufacturer", MAX_SHORT), item.path("parkIt").asBoolean(false),
                    item.path("parkOutSide").asBoolean(false)));
        }
        recalls.sort((first, second) -> {
            if (first.reportDate() == null || second.reportDate() == null) {
                return first.reportDate() == null ? (second.reportDate() == null ? 0 : 1) : -1;
            }
            return second.reportDate().compareTo(first.reportDate());
        });
        return recalls;
    }

    /** The decoding notes of vPIC (ErrorText) unless the VIN decoded clean (ErrorCode "0"). */
    private static String notes(JsonNode result) {
        String code = text(result, "ErrorCode", 40);
        return code == null || "0".equals(code) ? null : text(result, "ErrorText", 500);
    }

    private static String text(JsonNode node, String field, int max) {
        JsonNode value = node.path(field);
        if (value.isMissingNode() || value.isNull() || value.isContainerNode()) {
            return null;
        }
        String text = value.asText().trim();
        if (text.isEmpty() || "NOT APPLICABLE".equals(text.toUpperCase(Locale.ROOT))) {
            return null;
        }
        return text.length() <= max ? text : text.substring(0, max);
    }

    private static Integer year(String value) {
        if (value == null) {
            return null;
        }
        try {
            int year = Integer.parseInt(value);
            return year >= 1950 && year <= 2100 ? year : null;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    /** "2.998832712" becomes "3.0". */
    private static String liters(String value) {
        if (value == null) {
            return null;
        }
        try {
            double liters = Double.parseDouble(value);
            return liters > 0 && liters < 30 ? String.format(Locale.ROOT, "%.1f", liters) : null;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static LocalDate date(String value) {
        if (value == null) {
            return null;
        }
        try {
            return LocalDate.parse(value, REPORT_DATE);
        } catch (DateTimeParseException exception) {
            return null;
        }
    }
}
