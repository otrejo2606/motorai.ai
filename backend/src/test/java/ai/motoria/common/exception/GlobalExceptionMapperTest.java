package ai.motoria.common.exception;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.payment.domain.Charge;
import jakarta.persistence.OptimisticLockException;
import jakarta.transaction.RollbackException;
import jakarta.ws.rs.core.Response;
import org.hibernate.StaleObjectStateException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * A lost race is a 409 the client can repeat, a rule guarded by a domain class is a 4xx; none of them is a 500 and
 * none shows the internal message.
 */
class GlobalExceptionMapperTest {

    private final GlobalExceptionMapper mapper = new GlobalExceptionMapper();

    @Test
    void anOptimisticLockFailureIsARetryableConflict() {
        Response response = mapper.toResponse(new OptimisticLockException("Row was updated: Charge#1234"));

        assertEquals(409, response.getStatus());
        ErrorResponse body = (ErrorResponse) response.getEntity();
        assertEquals("CONCURRENT_MODIFICATION", body.code());
        assertFalse(body.message().contains("Charge"));
    }

    @Test
    void theConflictIsFoundWhenTheCommitWrapsIt() {
        RollbackException rollback = new RollbackException("ARJUNA016053: Could not commit transaction.");
        rollback.initCause(new OptimisticLockException(new StaleObjectStateException("PartOffer", UUID.randomUUID())));

        Response response = mapper.toResponse(new IllegalStateException(rollback));

        assertEquals(409, response.getStatus());
        assertEquals("CONCURRENT_MODIFICATION", ((ErrorResponse) response.getEntity()).code());
    }

    @Test
    void aHibernateStaleStateIsAConflictToo() {
        assertEquals(409, mapper.toResponse(new StaleObjectStateException("PartOffer", UUID.randomUUID())).getStatus());
        assertEquals(409, mapper.toResponse(new jakarta.persistence.PessimisticLockException("locked")).getStatus());
    }

    @Test
    void anIllegalStateOfADomainClassIsAConflictWithoutItsMessage() {
        Charge charge = Charge.open(ChargePurpose.INSPECTION, UUID.randomUUID(), UUID.randomUUID(),
                new BigDecimal("15000.00"), "CRC", "Certificación", "sandbox", Instant.now().plusSeconds(60));
        IllegalStateException domain = assertThrows(IllegalStateException.class, () -> charge.markRefunded(Instant.now()));

        Response response = mapper.toResponse(domain);

        assertEquals(409, response.getStatus());
        ErrorResponse body = (ErrorResponse) response.getEntity();
        assertEquals("INVALID_STATE", body.code());
        assertFalse(body.message().contains("PENDING"), "the internal message stays in the log");
    }

    @Test
    void anIllegalArgumentOfADomainClassIsABadRequestWithoutItsMessage() {
        IllegalArgumentException domain = assertThrows(IllegalArgumentException.class,
                () -> Charge.open(ChargePurpose.INSPECTION, UUID.randomUUID(), UUID.randomUUID(), BigDecimal.ZERO, "CRC",
                        "Certificación", "sandbox", Instant.now()));

        Response response = mapper.toResponse(domain);

        assertEquals(400, response.getStatus());
        ErrorResponse body = (ErrorResponse) response.getEntity();
        assertEquals("INVALID_REQUEST", body.code());
        assertFalse(body.message().contains("positive"));
    }

    @Test
    void theSameExceptionsFromAnywhereElseStayAnInternalError() {
        assertEquals(500, mapper.toResponse(new IllegalStateException("No service handles X")).getStatus());
        assertEquals(500, mapper.toResponse(new IllegalArgumentException("bug")).getStatus());
        assertEquals(500, mapper.toResponse(new NullPointerException()).getStatus());
    }
}
