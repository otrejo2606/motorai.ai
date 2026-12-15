package ai.motoria.common.security;

import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerResponseContext;
import jakarta.ws.rs.container.ContainerResponseFilter;
import jakarta.ws.rs.ext.Provider;

@Provider
public class SecurityHeadersFilter implements ContainerResponseFilter {

    @Override
    public void filter(ContainerRequestContext requestContext, ContainerResponseContext responseContext) {
        // A resource may set a narrower policy of its own (the HTML pages for robots: add-seo-portal, add-promocion-redes);
        // adding a second header would intersect both and block what the resource allows.
        defaultHeader(responseContext, "Content-Security-Policy", "default-src 'self'");
        defaultHeader(responseContext, "X-Content-Type-Options", "nosniff");
        defaultHeader(responseContext, "X-Frame-Options", "DENY");
        defaultHeader(responseContext, "Referrer-Policy", "strict-origin-when-cross-origin");
        defaultHeader(responseContext, "Permissions-Policy", "geolocation=(), microphone=()");
        defaultHeader(responseContext, "Strict-Transport-Security", "max-age=31536000; includeSubDomains");
    }

    private static void defaultHeader(ContainerResponseContext responseContext, String name, String value) {
        if (!responseContext.getHeaders().containsKey(name)) {
            responseContext.getHeaders().add(name, value);
        }
    }
}
