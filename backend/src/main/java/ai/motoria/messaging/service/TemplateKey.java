package ai.motoria.messaging.service;

/**
 * Templates the platform uses (add-whatsapp-asistente, design D5). Their names come from configuration and each one
 * must be approved by Meta, in Spanish, with exactly {@link #parameters} body parameters ({{1}}, {{2}}...).
 */
public enum TemplateKey {
    /** «Hola. Su verificación Motoria tiene novedades: {{1}}. Escríbanos aquí para más detalle.» */
    VERIFICATION_UPDATE(1, "UTILITY"),
    /** «Hola. Su solicitud o caso de respaldo tiene novedades: {{1}}. Escríbanos aquí para más detalle.» */
    COVERAGE_UPDATE(1, "UTILITY"),
    /** «Hola, {{1}}. Tenemos una respuesta a su consulta en Motoria. Responda este mensaje para continuar.» */
    REOPEN(1, "UTILITY");

    private final int parameters;
    private final String category;

    TemplateKey(int parameters, String category) {
        this.parameters = parameters;
        this.category = category;
    }

    public int parameters() {
        return parameters;
    }

    public String category() {
        return category;
    }
}
