package ai.motoria.subscription.dto;

import ai.motoria.common.port.AgencyPlanPort;

import java.math.BigDecimal;
import java.util.List;

/** Public table of agency plans (add-plan-maestro-comercial D5). */
public final class AgencyPlanViews {

    private AgencyPlanViews() {
    }

    /**
     * @param active       false during the pilot: agencies publish for free and the table is «after the pilot»
     * @param quoteAbove   more listings than this: ask for a quote; null without plans
     * @param contactEmail where agencies write; null when not configured (the portal offers WhatsApp)
     */
    public record Catalog(List<Plan> plans, String currency, boolean active, Integer quoteAbove, String contactEmail) {
    }

    public record Plan(String code, int maxListings, BigDecimal monthlyPrice, String currency) {

        public static Plan of(AgencyPlanPort.Plan plan) {
            return new Plan(plan.code(), plan.maxListings(), plan.monthlyPrice(), plan.currency());
        }
    }
}
