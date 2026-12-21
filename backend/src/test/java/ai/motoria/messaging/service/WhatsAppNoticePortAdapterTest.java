package ai.motoria.messaging.service;

import ai.motoria.common.port.WhatsAppNoticePort;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-mi-garaje: the garage reminder uses the proactive path; with the templates off it is only recorded. */
class WhatsAppNoticePortAdapterTest {

    private final ProactiveNotifier notifier = mock(ProactiveNotifier.class);

    private WhatsAppNoticePortAdapter adapter(boolean enabled) {
        WhatsAppNoticePortAdapter adapter = new WhatsAppNoticePortAdapter();
        adapter.settings = TestSettings.create();
        adapter.settings.notificationsEnabled = enabled;
        adapter.proactiveNotifier = notifier;
        return adapter;
    }

    @Test
    void withTheTemplatesOffNothingLeaves() {
        assertEquals(WhatsAppNoticePort.Outcome.DISABLED, adapter(false).send(UUID.randomUUID(),
                WhatsAppNoticePort.Notice.INSURANCE_RENEWAL, "el seguro de BCD123 vence el 15/01/2027"));
        verify(notifier, never()).send(any(), any(), anyString());
    }

    @Test
    void onlyNumbersWithConsentGetTheRenewalTemplate() {
        UUID person = UUID.randomUUID();
        when(notifier.send(person, TemplateKey.INSURANCE_RENEWAL, "texto")).thenReturn(1);
        assertEquals(WhatsAppNoticePort.Outcome.SENT,
                adapter(true).send(person, WhatsAppNoticePort.Notice.INSURANCE_RENEWAL, "texto"));
        UUID other = UUID.randomUUID();
        when(notifier.send(other, TemplateKey.INSURANCE_RENEWAL, "texto")).thenReturn(0);
        assertEquals(WhatsAppNoticePort.Outcome.NO_CONSENT,
                adapter(true).send(other, WhatsAppNoticePort.Notice.INSURANCE_RENEWAL, "texto"));
        assertEquals("motoria_garaje_seguro", adapter(true).settings.template(TemplateKey.INSURANCE_RENEWAL));
    }
}
