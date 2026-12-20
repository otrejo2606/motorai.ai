package ai.motoria.messaging.service;

import ai.motoria.messaging.integration.WhatsAppGateway;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** add-whatsapp-asistente D5: template names from configuration, parameters cleaned as Meta requires. */
class TemplateRegistryTest {

    @Test
    void buildsTheConfiguredTemplateWithCleanParameters() {
        TemplateRegistry registry = new TemplateRegistry();
        registry.settings = TestSettings.create();

        WhatsAppGateway.TemplateMessage message = registry.build(TemplateKey.COVERAGE_UPDATE,
                List.of("Su solicitud\nMOT-23456:\tCotización recibida"));

        assertEquals("motoria_respaldo_estado", message.name());
        assertEquals("es", message.language());
        assertEquals(List.of("Su solicitud MOT-23456: Cotización recibida"), message.bodyParameters());
        assertEquals("-", TemplateRegistry.clean("  "));
        assertThrows(IllegalArgumentException.class, () -> registry.build(TemplateKey.REOPEN, List.of()));
        assertEquals(3, registry.entries().size());
    }
}
