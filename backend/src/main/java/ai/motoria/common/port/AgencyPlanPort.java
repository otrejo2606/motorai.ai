package ai.motoria.common.port;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * Monthly plans of agencies (add-plan-maestro-comercial D5), implemented by {@code subscription} from configuration.
 * The plan of an agency contract (OmniaBrain) fixes its {@code maxListings}: the most listings in review or published
 * at once.
 */
public interface AgencyPlanPort {

    List<Plan> plans();

    default Optional<Plan> find(String code) {
        if (code == null || code.isBlank()) {
            return Optional.empty();
        }
        String wanted = code.strip();
        return plans().stream().filter(plan -> plan.code().equalsIgnoreCase(wanted)).findFirst();
    }

    /**
     * @param code         plan reference shared with OmniaBrain (for example AGENCIA-25)
     * @param maxListings  active listings at once
     * @param monthlyPrice price per month in {@code currency}
     */
    record Plan(String code, int maxListings, BigDecimal monthlyPrice, String currency) {
    }
}
