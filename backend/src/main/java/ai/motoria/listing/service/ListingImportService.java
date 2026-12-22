package ai.motoria.listing.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.MotoriaException;
import ai.motoria.common.port.GeoPlace;
import ai.motoria.common.port.GeoPlacePort;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.listing.domain.Province;
import ai.motoria.listing.domain.VehicleStock;
import ai.motoria.listing.domain.Transmission;
import ai.motoria.listing.dto.CreateListingRequest;
import ai.motoria.listing.dto.ListingImportViews.ImportReport;
import ai.motoria.listing.dto.ListingImportViews.ImportRow;
import ai.motoria.listing.dto.ListingImportViews.ParsedListing;
import ai.motoria.listing.dto.ListingResponse;
import ai.motoria.listing.exception.ListingErrorCodes;
import io.quarkus.logging.Log;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Bringing an existing inventory to Motoria (add-captacion-mercado D6): a pasted listing is read into a suggestion
 * (nothing stored), and a dealer CSV creates one DRAFT per row, each row in its own transaction so one bad row does not
 * stop the rest. The drafts still need photos and review before they are published.
 */
@ApplicationScoped
public class ListingImportService {

    public static final int MAX_ROWS = 300;
    public static final int MAX_BYTES = 512 * 1024;
    static final List<String> COLUMNS = List.of("placa", "precio", "moneda", "km", "provincia", "transmision", "titulo",
            "descripcion", "negociable", "canton", "nuevo");
    static final List<String> REQUIRED = List.of("placa", "precio", "km", "provincia", "transmision");

    @Inject
    ListingService listingService;

    @Inject
    VehicleRegistryPort vehicleRegistryPort;

    @Inject
    GeoPlacePort geoPlacePort;

    @ConfigProperty(name = "motoria.listing.import.country", defaultValue = "CR")
    String country;

    public ParsedListing parseText(String text) {
        if (text == null || text.isBlank()) {
            throw new InvalidRequestException(ListingErrorCodes.IMPORT_TEXT_EMPTY, "Paste the text of the listing");
        }
        return ListingTextParser.parse(text);
    }

    @Audited
    public ImportReport importCsv(String csv) {
        if (csv == null || csv.isBlank()) {
            throw new InvalidRequestException(ListingErrorCodes.IMPORT_CSV_INVALID, "The file is empty");
        }
        if (csv.length() > MAX_BYTES) {
            throw new InvalidRequestException(ListingErrorCodes.IMPORT_CSV_TOO_LARGE, "The file is too large");
        }
        List<List<String>> rows;
        try {
            rows = CsvReader.read(csv);
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException(ListingErrorCodes.IMPORT_CSV_INVALID, exception.getMessage());
        }
        if (rows.isEmpty()) {
            throw new InvalidRequestException(ListingErrorCodes.IMPORT_CSV_INVALID, "The file is empty");
        }
        Map<String, Integer> header = header(rows.get(0));
        if (rows.size() - 1 > MAX_ROWS) {
            throw new InvalidRequestException(ListingErrorCodes.IMPORT_CSV_TOO_LARGE,
                    "At most " + MAX_ROWS + " vehicles per file");
        }
        List<ImportRow> report = new ArrayList<>();
        int created = 0;
        for (int i = 1; i < rows.size(); i++) {
            ImportRow row = importRow(i + 1, rows.get(i), header);
            if ("CREATED".equals(row.status())) {
                created++;
            }
            report.add(row);
        }
        return new ImportReport(report.size(), created, report.size() - created, report);
    }

    private ImportRow importRow(int number, List<String> values, Map<String, Integer> header) {
        String plate = value(values, header, "placa");
        try {
            CreateListingRequest request = toRequest(values, header);
            // Cantón: recomendado. Sin columna, vacío o no reconocido, la fila se crea igual y lleva un aviso.
            List<String> warnings = new ArrayList<>();
            String cantonCode = canton(value(values, header, "canton"), request.province(), warnings);
            ListingResponse listing = QuarkusTransaction.requiringNew().call(() -> {
                var vehicleId = vehicleRegistryPort.registerPlate(country, plate);
                return listingService.createImported(new CreateListingRequest(vehicleId, request.price(), request.currency(),
                        request.mileage(), request.province(), request.transmission(), null, request.negotiable(),
                        request.title(), request.description(), null, null, null, null, request.stock(), cantonCode,
                        null));
            });
            return new ImportRow(number, plate, "CREATED", listing.id(), null, null, null, null, null,
                    List.copyOf(warnings));
        } catch (RowException exception) {
            return new ImportRow(number, plate, "FAILED", null, exception.code, exception.getMessage(),
                    exception.column, exception.reason, exception.value, List.of());
        } catch (MotoriaException exception) {
            return new ImportRow(number, plate, "FAILED", null, exception.getCode(), exception.getMessage());
        } catch (RuntimeException exception) {
            Log.warnv(exception, "listing.import.row-failed row={0}", number);
            return new ImportRow(number, plate, "FAILED", null, ListingErrorCodes.IMPORT_CSV_INVALID,
                    "The row could not be imported");
        }
    }

    private CreateListingRequest toRequest(List<String> values, Map<String, Integer> header) {
        if (value(values, header, "placa") == null) {
            throw new RowException("placa", "REQUIRED", null, "The plate is required");
        }
        String rawPrice = value(values, header, "precio");
        BigDecimal price = number(rawPrice, "precio");
        if (price == null) {
            throw new RowException("precio", "REQUIRED", null, "The price is required");
        }
        if (price.signum() <= 0 || price.compareTo(new BigDecimal("9999999999")) > 0) {
            throw new RowException("precio", "OUT_OF_RANGE", rawPrice, "The price must be a positive number");
        }
        String currency = value(values, header, "moneda");
        currency = currency == null ? null : currency.toUpperCase(Locale.ROOT).replace("₡", "CRC").replace("$", "USD");
        if (currency != null && !currency.equals("CRC") && !currency.equals("USD")) {
            throw new RowException("moneda", "UNKNOWN_VALUE", currency, "The currency must be CRC or USD");
        }
        String rawKm = value(values, header, "km");
        BigDecimal km = number(rawKm, "km");
        if (km == null) {
            throw new RowException("km", "REQUIRED", null, "The mileage is required");
        }
        if (km.signum() < 0 || km.compareTo(BigDecimal.valueOf(2_000_000)) > 0) {
            throw new RowException("km", "OUT_OF_RANGE", rawKm, "The mileage must be between 0 and 2000000");
        }
        Province province = province(value(values, header, "provincia"));
        Transmission transmission = transmission(value(values, header, "transmision"));
        String title = value(values, header, "titulo");
        if (title != null && title.length() > 120) {
            throw new RowException("titulo", "TOO_LONG", null, "The title has more than 120 characters");
        }
        String description = value(values, header, "descripcion");
        if (description != null && description.length() > 1024) {
            throw new RowException("descripcion", "TOO_LONG", null, "The description has more than 1024 characters");
        }
        String negotiable = value(values, header, "negociable");
        boolean isNegotiable = negotiable != null && ListingTextParser.fold(negotiable).matches("si|s|yes|true|1|x");
        // add-atajos-agencia-premium: optional column «nuevo» (si/no) marks a 0 km vehicle.
        String brandNew = value(values, header, "nuevo");
        VehicleStock stock = brandNew != null && ListingTextParser.fold(brandNew).matches("si|s|yes|true|1|x")
                ? VehicleStock.NEW : VehicleStock.USED;
        return new CreateListingRequest(null, price, currency, km.intValue(), province, transmission, null,
                isNegotiable, title, description, null, null, null, null, stock);
    }

    private static Map<String, Integer> header(List<String> row) {
        Map<String, Integer> header = new HashMap<>();
        for (int i = 0; i < row.size(); i++) {
            String name = ListingTextParser.fold(row.get(i)).replaceAll("[^a-z]", "");
            if (COLUMNS.contains(name)) {
                header.putIfAbsent(name, i);
            }
        }
        List<String> missing = REQUIRED.stream().filter(column -> !header.containsKey(column)).toList();
        if (!missing.isEmpty()) {
            throw new InvalidRequestException(ListingErrorCodes.IMPORT_CSV_INVALID,
                    "Missing columns: " + String.join(", ", missing), missing);
        }
        return header;
    }

    private static String value(List<String> values, Map<String, Integer> header, String column) {
        Integer index = header.get(column);
        if (index == null || index >= values.size()) {
            return null;
        }
        String value = values.get(index).trim();
        if (value.isEmpty()) {
            return null;
        }
        // Never keep spreadsheet formulas (CSV injection when the file is exported again).
        return value.replaceFirst("^[=+@\\t\\r-]+(?=\\D)", "");
    }

    private static BigDecimal number(String value, String column) {
        if (value == null) {
            return null;
        }
        String clean = value.replaceAll("[₡$\\s]", "").replaceAll("(?<=\\d)[.,](?=\\d{3}(\\D|$))", "")
                .replace(',', '.');
        try {
            return new BigDecimal(clean);
        } catch (NumberFormatException exception) {
            throw new RowException(column, "NOT_A_NUMBER", value, "Not a number: " + value);
        }
    }

    private static Province province(String value) {
        if (value == null) {
            throw new RowException("provincia", "REQUIRED", null, "The province is required");
        }
        String code = ListingTextParser.fold(value).trim().replaceAll("[\\s_-]+", "_").toUpperCase(Locale.ROOT);
        try {
            return Province.valueOf(code);
        } catch (IllegalArgumentException exception) {
            throw new RowException("provincia", "UNKNOWN_VALUE", value, "Unknown province: " + value);
        }
    }

    private static Transmission transmission(String value) {
        if (value == null) {
            throw new RowException("transmision", "REQUIRED", null, "The transmission is required");
        }
        String folded = ListingTextParser.fold(value).trim();
        return switch (folded) {
            case "manual", "estandar", "standard", "mecanica", "mecanico" -> Transmission.MANUAL;
            case "automatica", "automatico", "automatic", "auto" -> Transmission.AUTOMATIC;
            case "cvt" -> Transmission.CVT;
            case "doble embrague", "dual_clutch", "dual clutch", "dct" -> Transmission.DUAL_CLUTCH;
            default -> {
                try {
                    yield Transmission.valueOf(folded.toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException exception) {
                    throw new RowException("transmision", "UNKNOWN_VALUE", value, "Unknown transmission: " + value);
                }
            }
        };
    }

    /** The canton code of a CSV cell (name or 3-digit code) inside the row province; null plus a warning otherwise. */
    private String canton(String value, Province province, List<String> warnings) {
        if (value == null) {
            warnings.add("CANTON_MISSING");
            return null;
        }
        String text = value.trim();
        java.util.Optional<GeoPlace> place = text.matches("[1-7][0-9]{2}")
                ? geoPlacePort.find(text, null)
                : geoPlacePort.cantonByName(province.name(), text);
        if (place.isEmpty() || !province.name().equals(place.get().province())) {
            warnings.add("CANTON_UNKNOWN");
            return null;
        }
        return place.get().cantonCode();
    }

    static final class RowException extends RuntimeException {
        final String code;
        final String column;
        final String reason;
        final String value;

        RowException(String column, String reason, String value, String message) {
            super(column + ": " + message);
            this.code = ListingErrorCodes.IMPORT_CSV_INVALID;
            this.column = column;
            this.reason = reason;
            this.value = value;
        }
    }
}
