package ai.motoria.inspection.service;

import ai.motoria.inspection.domain.DtcSeverity;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * Settings of the OBD reading (add-lectura-obd, design D3 and D4). Every value has a default.
 */
@ApplicationScoped
public class ObdSettings {

    /** Severity of a code that neither the catalog nor a rule covers. */
    @ConfigProperty(name = "motoria.inspection.obd.default-severity", defaultValue = "MEDIUM")
    DtcSeverity defaultSeverity = DtcSeverity.MEDIUM;

    /** Least severity of an active code that suspends the seal (mechanical risk) and turns the module red. */
    @ConfigProperty(name = "motoria.inspection.obd.seal-critical-min-severity", defaultValue = "CRITICAL")
    DtcSeverity sealCriticalMinSeverity = DtcSeverity.CRITICAL;

    @ConfigProperty(name = "motoria.inspection.obd.max-file-bytes", defaultValue = "5242880")
    int maxFileBytes = 5_242_880;

    @ConfigProperty(name = "motoria.inspection.obd.max-pdf-pages", defaultValue = "30")
    int maxPdfPages = 30;

    /** Difference between the odometer of the report and the reference that raises the warning. */
    @ConfigProperty(name = "motoria.inspection.obd.km-tolerance", defaultValue = "1000")
    int kmTolerance = 1000;

    /** Ask the AI reading when the rules find no code in a text report (photos and scanned PDFs always use it). */
    @ConfigProperty(name = "motoria.inspection.obd.ai-fallback", defaultValue = "true")
    boolean aiFallback = true;

    /** Most characters of a report text sent to the AI reading. */
    static final int MAX_AI_TEXT = 60_000;

    public boolean aiFallback() {
        return aiFallback;
    }

    public DtcSeverity defaultSeverity() {
        return defaultSeverity;
    }

    public DtcSeverity sealCriticalMinSeverity() {
        return sealCriticalMinSeverity;
    }

    public int maxFileBytes() {
        return maxFileBytes;
    }

    public int maxPdfPages() {
        return maxPdfPages;
    }

    public int kmTolerance() {
        return kmTolerance;
    }
}
