package ai.motoria.listing.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.MotoriaException;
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
            "descripcion", "negociable");
    static final List<String> REQUIRED = List.of("placa", "precio", "km", "provincia", "transmision");

    @Inject
    ListingService listingService;

    @Inject
    VehicleRegistryPort vehicleRegistryPort;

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
            ListingResponse listing = QuarkusTransaction.requiringNew().call(() -> {
                var vehicleId = vehicleRegistryPort.registerPlate(country, plate);
                return listingService.createImported(new CreateListingRequest(vehicleId, request.price(), request.currency(),
                        request.mileage(), request.province(), request.transmission(), null, request.negotiable(),
                        request.title(), request.description(), null, null, null, null, request.stock()));
            });
            return new ImportRow(number, plate, "CREATED", listing.id(), null, null);
        } catch (RowException exception) {
            return new ImportRow(number, plate, "FAILED", null, exception.code, exception.getMessage());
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
            throw new RowException("placa", "The plate is required");
        }
        BigDecimal price = number(value(values, header, "precio"), "precio");
        if (price == null || price.signum() <= 0 || price.compareTo(new BigDecimal("9999999999")) > 0) {
            throw new RowException("precio", "The price must be a positive number");
        }
        String currency = value(values, header, "moneda");
        currency = currency == null ? null : currency.toUpperCase(Locale.ROOT).replace("₡", "CRC").replace("$", "USD");
        if (currency != null && !currency.equals("CRC") && !currency.equals("USD")) {
            throw new RowException("moneda", "The currency must be CRC or USD");
        }
        BigDecimal km = number(value(values, header, "km"), "km");
        if (km == null || km.signum() < 0 || km.compareTo(BigDecimal.valueOf(2_000_000)) > 0) {
            throw new RowException("km", "The mileage must be between 0 and 2000000");
        }
        Province province = province(value(values, header, "provincia"));
        Transmission transmission = transmission(value(values, header, "transmision"));
        String title = value(values, header, "titulo");
        if (title != null && title.length() > 120) {
            throw new RowException("titulo", "The title has more than 120 characters");
        }
        String description = value(values, header, "descripcion");
        if (description != null && description.length() > 1024) {
            throw new RowException("descripcion", "The description has more than 1024 characters");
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
            throw new RowException(column, "Not a number: " + value);
        }
    }

    private static Province province(String value) {
        if (value == null) {
            throw new RowException("provincia", "The province is required");
        }
        String code = ListingTextParser.fold(value).trim().replace(' ', '_').toUpperCase(Locale.ROOT);
        try {
            return Province.valueOf(code);
        } catch (IllegalArgumentException exception) {
            throw new RowException("provincia", "Unknown province: " + value);
        }
    }

    private static Transmission transmission(String value) {
        if (value == null) {
            throw new RowException("transmision", "The transmission is required");
        }
        String folded = ListingTextParser.fold(value).trim();
        return switch (folded) {
            case "manual", "estandar", "standard", "mecanica" -> Transmission.MANUAL;
            case "automatica", "automatico", "automatic", "auto" -> Transmission.AUTOMATIC;
            case "cvt" -> Transmission.CVT;
            case "doble embrague", "dual_clutch", "dct" -> Transmission.DUAL_CLUTCH;
            default -> {
                try {
                    yield Transmission.valueOf(folded.toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException exception) {
                    throw new RowException("transmision", "Unknown transmission: " + value);
                }
            }
        };
    }

    static final class RowException extends RuntimeException {
        final String code;

        RowException(String column, String message) {
            super(column + ": " + message);
            this.code = ListingErrorCodes.IMPORT_CSV_INVALID;
        }
    }
}
