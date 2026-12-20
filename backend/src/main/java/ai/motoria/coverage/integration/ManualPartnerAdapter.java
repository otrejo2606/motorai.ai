package ai.motoria.coverage.integration;

import ai.motoria.coverage.domain.CoverageProduct;
import jakarta.enterprise.context.ApplicationScoped;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Pilot adapter (design D7): no automatic integration. It builds the link with which the buyer continues with the
 * partner (WhatsApp with the code or the partner's portal); the operator loads quotes and issues in the backoffice.
 */
@ApplicationScoped
public class ManualPartnerAdapter implements InsurancePartnerPort, WarrantyProviderPort {

    @Override
    public PartnerHandoff requestQuote(PartnerDispatch dispatch) {
        return handoff(dispatch);
    }

    @Override
    public PartnerHandoff requestEligibility(PartnerDispatch dispatch) {
        return handoff(dispatch);
    }

    static PartnerHandoff handoff(PartnerDispatch dispatch) {
        String message = message(dispatch);
        String whatsapp = null;
        if (dispatch.partnerWhatsapp() != null) {
            String digits = dispatch.partnerWhatsapp().replaceAll("\\D", "");
            if (digits.length() >= 8) {
                whatsapp = "https://wa.me/" + digits + "?text=" + URLEncoder.encode(message, StandardCharsets.UTF_8)
                        .replace("+", "%20");
            }
        }
        return new PartnerHandoff(PartnerHandoff.MANUAL, whatsapp, dispatch.partnerPortalUrl(), message);
    }

    static String message(PartnerDispatch dispatch) {
        String what = dispatch.product() == CoverageProduct.INSURANCE ? "cotizar un seguro"
                : dispatch.product() == CoverageProduct.WARRANTY ? "una garantía mecánica" : "financiamiento";
        String vehicle = dispatch.vehicle() == null ? "" : dispatch.vehicle().label();
        return "Hola, vengo de Motoria y quiero " + what + (vehicle.isBlank() ? "" : " para un " + vehicle)
                + ". Código de solicitud: " + dispatch.code() + ".";
    }
}
