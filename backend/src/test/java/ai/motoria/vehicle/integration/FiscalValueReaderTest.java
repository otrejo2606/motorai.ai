package ai.motoria.vehicle.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Lenient reading of the fiscal value of the Credid answer (add-valor-fiscal-estadisticas, D1). Fictitious amounts.
 */
class FiscalValueReaderTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "7500000|7500000.00",
            "7.500.000|7500000.00",
            "7,500,000|7500000.00",
            "7.500.000,50|7500000.50",
            "7,500,000.50|7500000.50",
            "7 500 000|7500000.00",
            "₡7.500.000|7500000.00",
            "CRC 7500000|7500000.00",
            "¢ 7.500.000,00|7500000.00",
            "7500000.5|7500000.50",
            "7500000,25|7500000.25",
            "12.500|12500.00",
    })
    void textFormatsAreAccepted(String text, String expected) {
        assertEquals(new BigDecimal(expected), FiscalValueReader.parse(text));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "N/D", "-7500000", "0", "0,00", "7.500.000 dólares", "1.2.3,4,5",
            "999999999999999"})
    void unreadableOrNonPositiveTextIsIgnored(String text) {
        assertNull(FiscalValueReader.parse(text));
    }

    @Test
    void numbersAndNestedPathsAreRead() throws Exception {
        JsonNode data = objectMapper.readTree("""
                {"ValorHacienda": 7500000.5, "Valores": {"Fiscal": "3.200.000"}, "Texto": true}
                """);

        assertEquals(new BigDecimal("7500000.50"), FiscalValueReader.read(data, "ValorHacienda"));
        assertEquals(new BigDecimal("3200000.00"), FiscalValueReader.read(data, " Valores.Fiscal "));
        assertNull(FiscalValueReader.read(data, "Texto"));
        assertNull(FiscalValueReader.read(data, "Valores"));
        assertNull(FiscalValueReader.read(data, "NoExiste"));
        assertNull(FiscalValueReader.read(data, "Valores..Fiscal"));
    }

    @Test
    void fieldNotConfiguredReadsNothing() throws Exception {
        JsonNode data = objectMapper.readTree("{\"ValorHacienda\": 7500000}");

        assertNull(FiscalValueReader.read(data, null));
        assertNull(FiscalValueReader.read(data, " "));
        assertNull(FiscalValueReader.read(null, "ValorHacienda"));
    }
}
