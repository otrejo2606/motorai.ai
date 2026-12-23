package ai.motoria.common.telemetry;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * An error of the portal or the backoffice as the browser reports it (frontend/packages/ui/src/errorReporting.ts).
 * The client redacts tokens, e-mails, document numbers and URL parameters before sending; the sizes match its cuts.
 * No field identifies the person: the request arrives without credentials.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ClientErrorReport(
        @NotBlank @Pattern(regexp = "portal-cliente|backoffice") String app,
        @NotBlank @Size(max = 64) @Pattern(regexp = "[A-Za-z0-9._+-]+") String release,
        @NotBlank @Pattern(regexp = UUID) String correlationId,
        @NotBlank @Pattern(regexp = UUID) String reportId,
        @NotBlank @Pattern(regexp = "render|error|unhandledrejection|chunk") String kind,
        @Size(max = 100) String name,
        @Size(max = 500) String message,
        @Size(max = 4000) String stack,
        @Size(max = 2000) String componentStack,
        @Size(max = 200) String path,
        @Size(max = 10) String language,
        @Size(max = 300) String userAgent,
        @Size(max = 40) String occurredAt) {

    static final String UUID = "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";
}
