package ai.motoria.ai.integration;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.MissingNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Texto de ejemplo del redactor simulado: kilometraje con separador de miles y sin afirmar verificaciones. */
class StubLlmAdapterCopyTest {

    @Test
    void mileageIsFormattedWithThousandsSeparator() {
        assertEquals(" Kilometraje declarado: 85\u00a0000 km.",
                StubLlmAdapter.mileageSentence(JsonNodeFactory.instance.numberNode(85000)));
        assertEquals(" Kilometraje declarado: 1\u00a0250\u00a0000 km.",
                StubLlmAdapter.mileageSentence(JsonNodeFactory.instance.textNode("1250000")));
    }

    @Test
    void missingMileageAddsNothing() {
        assertEquals("", StubLlmAdapter.mileageSentence(MissingNode.getInstance()));
        assertEquals("", StubLlmAdapter.mileageSentence(JsonNodeFactory.instance.nullNode()));
        assertEquals("", StubLlmAdapter.mileageSentence(JsonNodeFactory.instance.textNode("-")));
    }
}
