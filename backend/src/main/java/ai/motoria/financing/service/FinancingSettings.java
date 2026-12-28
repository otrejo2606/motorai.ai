package ai.motoria.financing.service;

import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.math.BigDecimal;

/**
 * Configuration of the qualified requests and the remuneration of the banks (add-estudio-crediticio D9 to D13). The
 * amounts are the Plan maestro's references in USD; what applies to a bank is what its agreement says.
 */
@ApplicationScoped
public class FinancingSettings {

    /** Days from the request in which acceptance and formalization are attributed to Motoria (without an agreement). */
    @ConfigProperty(name = "motoria.financing.attribution.days", defaultValue = "30")
    int attributionDays;

    /** Days the bank has to document a prior contact (without an agreement). */
    @ConfigProperty(name = "motoria.financing.attribution.prior-contact-days", defaultValue = "7")
    int priorContactDays;

    @ConfigProperty(name = "motoria.financing.remuneration.request-fee-opening", defaultValue = "30")
    BigDecimal requestFeeOpening;

    @ConfigProperty(name = "motoria.financing.remuneration.request-fee-target", defaultValue = "25")
    BigDecimal requestFeeTarget;

    /** No agreement can set a fee per request below it. */
    @ConfigProperty(name = "motoria.financing.remuneration.request-fee-floor", defaultValue = "20")
    BigDecimal requestFeeFloor;

    @ConfigProperty(name = "motoria.financing.remuneration.disbursement-pct", defaultValue = "0.85")
    BigDecimal disbursementPct;

    @ConfigProperty(name = "motoria.financing.remuneration.leasing-pct", defaultValue = "1.00")
    BigDecimal leasingPct;

    @ConfigProperty(name = "motoria.financing.remuneration.min-fee", defaultValue = "100")
    BigDecimal minFee;

    @ConfigProperty(name = "motoria.financing.remuneration.max-fee", defaultValue = "500")
    BigDecimal maxFee;

    public int attributionDays() {
        return attributionDays;
    }

    public int priorContactDays() {
        return priorContactDays;
    }

    public BigDecimal requestFeeOpening() {
        return requestFeeOpening;
    }

    public BigDecimal requestFeeTarget() {
        return requestFeeTarget;
    }

    public BigDecimal requestFeeFloor() {
        return requestFeeFloor;
    }

    public BigDecimal disbursementPct() {
        return disbursementPct;
    }

    public BigDecimal leasingPct() {
        return leasingPct;
    }

    public BigDecimal minFee() {
        return minFee;
    }

    public BigDecimal maxFee() {
        return maxFee;
    }
}
