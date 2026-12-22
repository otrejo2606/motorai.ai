package ai.motoria.notary.service;

import io.quarkus.runtime.LaunchMode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DigitalSignatureProducerTest {

    @Test
    void fakeAdapterIsRefusedInProductionWithoutDemoProfile() {
        assertThrows(IllegalStateException.class,
                () -> DigitalSignatureProducer.select(true, "fake", LaunchMode.NORMAL, List.of("prod")));
    }

    @Test
    void fakeAdapterIsAllowedWithDemoProfileAndInTests() {
        assertInstanceOf(DigitalSignaturePort.Fake.class, DigitalSignatureProducer.select(true, "fake", LaunchMode.NORMAL, List.of("prod", "demo")));
        assertInstanceOf(DigitalSignaturePort.Fake.class, DigitalSignatureProducer.select(true, "fake", LaunchMode.TEST, List.of("test")));
    }

    @Test
    void disabledByDefault() {
        assertInstanceOf(DigitalSignaturePort.Disabled.class, DigitalSignatureProducer.select(false, "fake", LaunchMode.NORMAL, List.of("prod")));
    }
}
