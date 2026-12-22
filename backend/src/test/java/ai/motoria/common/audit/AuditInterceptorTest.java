package ai.motoria.common.audit;

import ai.motoria.common.exception.NotFoundException;
import io.quarkus.security.identity.SecurityIdentity;
import io.vertx.ext.web.RoutingContext;
import jakarta.enterprise.inject.Instance;
import jakarta.interceptor.InvocationContext;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuditInterceptorTest {

    static class PaymentDesk {
        public String refund(UUID chargeId, String reason) {
            return "ok";
        }
    }

    AuditInterceptor interceptor;
    AuditLogWriter writer;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        interceptor = new AuditInterceptor();
        JsonWebToken jwt = mock(JsonWebToken.class);
        when(jwt.getSubject()).thenReturn("admin-1");
        interceptor.jwt = jwt;
        SecurityIdentity identity = mock(SecurityIdentity.class);
        when(identity.isAnonymous()).thenReturn(false);
        when(identity.getRoles()).thenReturn(Set.of("BACKOFFICE", "ADMIN"));
        Instance<SecurityIdentity> identities = mock(Instance.class);
        when(identities.isResolvable()).thenReturn(true);
        when(identities.get()).thenReturn(identity);
        interceptor.identity = identities;
        Instance<RoutingContext> routing = mock(Instance.class);
        when(routing.isResolvable()).thenReturn(false);
        interceptor.routingContext = routing;
        writer = mock(AuditLogWriter.class);
        interceptor.writer = writer;
    }

    private InvocationContext call(Object[] args, Callable<Object> body) throws Exception {
        Method method = PaymentDesk.class.getMethod("refund", UUID.class, String.class);
        return new InvocationContext() {
            public Object getTarget() { return null; }
            public Object getTimer() { return null; }
            public Method getMethod() { return method; }
            public Constructor<?> getConstructor() { return null; }
            public Object[] getParameters() { return args; }
            public void setParameters(Object[] params) { }
            public Map<String, Object> getContextData() { return Map.of(); }
            public Object proceed() throws Exception { return body.call(); }
        };
    }

    @Test
    void successfulActionIsRecordedWithIdsButWithoutOtherArguments() throws Exception {
        UUID charge = UUID.randomUUID();
        interceptor.logAudit(call(new Object[] {charge, "cliente Ana Pérez, cédula 1-1111-1111"}, () -> "ok"));
        ArgumentCaptor<AuditEntry> entry = ArgumentCaptor.forClass(AuditEntry.class);
        verify(writer).write(entry.capture());
        assertEquals("admin-1", entry.getValue().actor());
        assertEquals("ADMIN,BACKOFFICE", entry.getValue().roles());
        assertEquals("PaymentDesk.refund", entry.getValue().action());
        assertEquals("chargeId=" + charge, entry.getValue().resource());
        assertEquals("OK", entry.getValue().outcome());
        assertNull(entry.getValue().errorCode());
    }

    @Test
    void failedActionIsRecordedWithItsCode() throws Exception {
        assertThrows(NotFoundException.class, () -> interceptor.logAudit(call(new Object[] {UUID.randomUUID(), "x"}, () -> {
            throw new NotFoundException("CHARGE_NOT_FOUND", "no");
        })));
        ArgumentCaptor<AuditEntry> entry = ArgumentCaptor.forClass(AuditEntry.class);
        verify(writer).write(entry.capture());
        assertEquals("FAIL", entry.getValue().outcome());
        assertEquals("CHARGE_NOT_FOUND", entry.getValue().errorCode());
    }

    @Test
    void nestedAuditedCallsLeaveOneRow() throws Exception {
        Object[] args = {UUID.randomUUID(), "x"};
        interceptor.logAudit(call(args, () -> interceptor.logAudit(call(args, () -> "inner"))));
        verify(writer, times(1)).write(org.mockito.ArgumentMatchers.any());
    }
}
