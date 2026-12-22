package ai.motoria.common.audit;

import ai.motoria.common.exception.MotoriaException;
import io.quarkus.logging.Log;
import io.quarkus.security.identity.SecurityIdentity;
import io.vertx.ext.web.RoutingContext;
import jakarta.annotation.Priority;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import jakarta.interceptor.AroundInvoke;
import jakarta.interceptor.Interceptor;
import jakarta.interceptor.InvocationContext;
import org.eclipse.microprofile.jwt.JsonWebToken;

import java.lang.reflect.Method;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Audit trail of the sensitive actions (A09): every method annotated {@link Audited} (payments and refunds,
 * backoffice, commissions, notaries, credit...) leaves a row in audit.audit_log with the actor, its roles, the action,
 * the UUID parameters (ids of the resources; never other values, which may be personal data), the client address,
 * the outcome and the error code. Nested audited calls (a resource calling an audited service) leave one row: the
 * outermost one.
 */
@Audited
@Interceptor
@Priority(Interceptor.Priority.APPLICATION)
public class AuditInterceptor {

    private static final ThreadLocal<Integer> DEPTH = ThreadLocal.withInitial(() -> 0);

    @Inject
    JsonWebToken jwt;

    @Inject
    Instance<SecurityIdentity> identity;

    @Inject
    Instance<RoutingContext> routingContext;

    @Inject
    AuditLogWriter writer;

    @AroundInvoke
    Object logAudit(InvocationContext context) throws Exception {
        int depth = DEPTH.get();
        if (depth > 0) {
            DEPTH.set(depth + 1);
            try {
                return context.proceed();
            } finally {
                DEPTH.set(depth);
            }
        }
        String actor = actor();
        String action = context.getMethod().getDeclaringClass().getSimpleName() + "." + context.getMethod().getName();
        DEPTH.set(1);
        try {
            Object result = context.proceed();
            Log.infov("AUDIT OK | user={0} | action={1}", actor, action);
            record(context, actor, action, AuditEntry.OK, null);
            return result;
        } catch (Exception exception) {
            String code = exception instanceof MotoriaException motoria ? motoria.getCode()
                    : exception.getClass().getSimpleName();
            Log.warnv("AUDIT FAIL | user={0} | action={1} | error={2}", actor, action, code);
            record(context, actor, action, AuditEntry.FAIL, code);
            throw exception;
        } finally {
            DEPTH.remove();
        }
    }

    private void record(InvocationContext context, String actor, String action, String outcome, String errorCode) {
        try {
            writer.write(new AuditEntry(Instant.now(), actor, roles(), action, resourceIds(context.getMethod(),
                    context.getParameters()), clientIp(), outcome, errorCode));
        } catch (RuntimeException exception) {
            Log.errorv("AUDIT not recorded | action={0} | error={1}", action, exception.toString());
        }
    }

    private String actor() {
        try {
            if (jwt != null && jwt.getSubject() != null) {
                return jwt.getSubject();
            }
            if (identity.isResolvable() && !identity.get().isAnonymous()) {
                return identity.get().getPrincipal().getName();
            }
        } catch (RuntimeException ignored) {
            // No request context (scheduled job, message consumer).
        }
        return "anonymous";
    }

    private String roles() {
        try {
            if (identity.isResolvable() && !identity.get().isAnonymous()) {
                return String.join(",", new TreeSet<>(identity.get().getRoles()));
            }
        } catch (RuntimeException ignored) {
            // No request context.
        }
        return null;
    }

    private String clientIp() {
        try {
            if (routingContext.isResolvable() && routingContext.get().request().remoteAddress() != null) {
                // Resolved by Vert.x: X-Forwarded-For only from the trusted proxies.
                return routingContext.get().request().remoteAddress().hostAddress();
            }
        } catch (RuntimeException ignored) {
            // No HTTP request (job, consumer).
        }
        return null;
    }

    /** The UUID arguments as name=value; any other argument (texts, amounts, documents) is left out. */
    static String resourceIds(Method method, Object[] parameters) {
        if (parameters == null) {
            return null;
        }
        List<String> ids = new ArrayList<>();
        java.lang.reflect.Parameter[] declared = method.getParameters();
        for (int i = 0; i < parameters.length; i++) {
            if (parameters[i] instanceof UUID id) {
                String name = i < declared.length && declared[i].isNamePresent() ? declared[i].getName() : "arg" + i;
                ids.add(name + "=" + id);
            }
        }
        return ids.isEmpty() ? null : String.join(",", ids);
    }
}
