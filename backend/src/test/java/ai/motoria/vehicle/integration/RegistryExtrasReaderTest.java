package ai.motoria.vehicle.integration;

import ai.motoria.vehicle.domain.RegistryExtraKey;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * add-informe-vehiculo: the optional registry data are read only from the configured field names (none by default).
 * The field names used here are INVENTED for the test: Motoria has not confirmed them with Credid.
 */
class RegistryExtrasReaderTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String ANSWER = """
            {"ConsultaId": 1, "Dato": {"Bien": "BCD-123", "Marca": "TOYOTA", "Modelo": "COROLLA", "Anio": 2019,
              "campoInventadoTraspasos": 3,
              "Inscripcion": {"Fecha": "2019-05-14T00:00:00"},
              "campoInventadoAnotaciones": [{"Tipo": "DEMANDA", "Detalle": "Expediente 21-000123", "Vacio": null},
                                            "Texto suelto"],
              "vacio": "  ", "lista": []}}
            """;

    private static JsonNode data() throws Exception {
        return MAPPER.readTree(ANSWER).path("Dato");
    }

    @Test
    void withoutConfiguredNamesNothingIsRead() throws Exception {
        assertTrue(RegistryExtrasReader.read(data(), Map.of()).isEmpty());
        assertTrue(RegistryExtrasReader.read(data(), null).isEmpty());
        assertTrue(RegistryExtrasReader.read(null, Map.of(RegistryExtraKey.TRANSFER_COUNT, "x")).isEmpty());
        assertTrue(RegistryExtrasReader.read(data(), Map.of(RegistryExtraKey.TRANSFER_COUNT, " ")).isEmpty());
    }

    @Test
    void configuredPathsAreReadAsText() throws Exception {
        Map<RegistryExtraKey, String> extras = RegistryExtrasReader.read(data(), Map.of(
                RegistryExtraKey.TRANSFER_COUNT, "campoInventadoTraspasos",
                RegistryExtraKey.REGISTRATION_DATE, "Inscripcion.Fecha",
                RegistryExtraKey.ANNOTATIONS, "campoInventadoAnotaciones",
                RegistryExtraKey.COLLISION_ANNOTATION, "noExiste.tampoco"));
        assertEquals("3", extras.get(RegistryExtraKey.TRANSFER_COUNT));
        assertEquals("2019-05-14T00:00:00", extras.get(RegistryExtraKey.REGISTRATION_DATE));
        assertEquals("Tipo: DEMANDA, Detalle: Expediente 21-000123; Texto suelto",
                extras.get(RegistryExtraKey.ANNOTATIONS));
        assertFalse(extras.containsKey(RegistryExtraKey.COLLISION_ANNOTATION));
    }

    @Test
    void blankValuesEmptyListsAndBrokenPathsAreAbsent() throws Exception {
        assertTrue(RegistryExtrasReader.read(data(), Map.of(RegistryExtraKey.ANNOTATIONS, "vacio")).isEmpty());
        assertTrue(RegistryExtrasReader.read(data(), Map.of(RegistryExtraKey.ANNOTATIONS, "lista")).isEmpty());
        assertTrue(RegistryExtrasReader.read(data(), Map.of(RegistryExtraKey.ANNOTATIONS, "Inscripcion..Fecha"))
                .isEmpty());
    }

    @Test
    void aLongValueIsCut() throws Exception {
        JsonNode data = MAPPER.readTree("{\"x\":\"" + "a".repeat(3000) + "\"}");
        assertEquals(RegistryExtrasReader.MAX_LENGTH,
                RegistryExtrasReader.read(data, Map.of(RegistryExtraKey.ANNOTATIONS, "x"))
                        .get(RegistryExtraKey.ANNOTATIONS).length());
    }

    @Test
    void theCredidAdapterReadsNoExtraByDefaultAndOnlyTheConfiguredOnes() {
        CredidVehicleRegistryAdapter byDefault = new CredidVehicleRegistryAdapter(MAPPER,
                Optional.of("https://credid.example.test/api/Vehiculo"), Optional.of("test-token"),
                Duration.ofSeconds(5), Optional.of("ValorHacienda"));
        VehicleRegistryRecord plain = byDefault.parse(200, ANSWER, "BCD123");
        assertTrue(plain.found());
        assertTrue(plain.extras().isEmpty());

        CredidVehicleRegistryAdapter configured = new CredidVehicleRegistryAdapter(MAPPER,
                Optional.of("https://credid.example.test/api/Vehiculo"), Optional.of("test-token"),
                Duration.ofSeconds(5), Optional.of("ValorHacienda"), Optional.of("campoInventadoTraspasos"),
                Optional.of(" "), Optional.empty(), Optional.of("campoInventadoAnotaciones"));
        VehicleRegistryRecord record = configured.parse(200, ANSWER, "BCD123");
        assertEquals(Map.of(RegistryExtraKey.TRANSFER_COUNT, "3", RegistryExtraKey.ANNOTATIONS,
                "Tipo: DEMANDA, Detalle: Expediente 21-000123; Texto suelto"), record.extras());
        // The values never reach a log line through toString.
        assertFalse(record.toString().contains("Expediente"));
    }
}
