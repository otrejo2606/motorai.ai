package ai.motoria.notification.service;

import io.quarkus.runtime.LaunchMode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The destination of a one-time code is shown masked (add-modulo-notarios D2). */
class OneTimeCodeSenderTest {

    @Test
    void phonesAndEmailsAreMasked() {
        assertEquals("••• ••• 1234", OneTimeCodeSender.mask("SMS", "+506 8888-1234"));
        assertEquals("••• ••• 1234", OneTimeCodeSender.mask("WHATSAPP", "50688881234"));
        assertEquals("c•••@motoria.demo", OneTimeCodeSender.mask("EMAIL", "comprador@motoria.demo"));
    }

    @Test
    void theDevEchoIsIgnoredInProductionWithoutTheDemoProfile() {
        assertFalse(OneTimeCodeSender.echoAllowed(LaunchMode.NORMAL, List.of("prod")));
        assertTrue(OneTimeCodeSender.echoAllowed(LaunchMode.NORMAL, List.of("prod", "demo")));
        assertTrue(OneTimeCodeSender.echoAllowed(LaunchMode.TEST, List.of("test")));
    }
}
