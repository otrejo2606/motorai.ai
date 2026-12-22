package ai.motoria.notary.service;

import ai.motoria.common.security.ClientAddress;
import io.quarkus.vertx.http.runtime.CurrentVertxRequest;
import io.vertx.core.http.HttpServerRequest;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;

/**
 * IP and browser of the current request, for the evidence of an acceptance and the log of the file. Null outside an
 * HTTP request (jobs, payment callbacks).
 */
@ApplicationScoped
public class RequestOrigin {

    @Inject
    Instance<CurrentVertxRequest> current;

    public String ip() {
        try {
            return ClientAddress.resolve(request());
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private HttpServerRequest request() {
        if (!current.isResolvable() || current.get().getCurrent() == null) {
            return null;
        }
        return current.get().getCurrent().request();
    }

    public String userAgent() {
        try {
            HttpServerRequest request = request();
            String agent = request == null ? null : request.getHeader("User-Agent");
            return agent == null ? null : agent.length() > 300 ? agent.substring(0, 300) : agent;
        } catch (RuntimeException exception) {
            return null;
        }
    }
}
