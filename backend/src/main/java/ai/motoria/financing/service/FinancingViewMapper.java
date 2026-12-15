package ai.motoria.financing.service;

import ai.motoria.financing.domain.Bank;
import ai.motoria.financing.domain.BuyerProfile;
import ai.motoria.financing.domain.CreditApplication;
import ai.motoria.financing.domain.LoanProduct;
import ai.motoria.financing.domain.LoanTerms;
import ai.motoria.financing.dto.FinancingViews.ApplicationView;
import ai.motoria.financing.dto.FinancingViews.ProductRequest;
import ai.motoria.financing.dto.FinancingViews.ProductView;
import ai.motoria.financing.dto.FinancingViews.ProfileView;

import java.math.BigDecimal;

/** Entity to view conversions of the financing module. */
final class FinancingViewMapper {

    private FinancingViewMapper() {
    }

    static LoanTerms terms(ProductRequest request) {
        return new LoanTerms(request.name().trim(), request.currency(), request.annualRate(), request.rateType(),
                request.minDownPaymentPct(), request.minTermMonths(), request.maxTermMonths(),
                request.maxDebtRatioPct(),
                request.originationFeePct() == null ? BigDecimal.ZERO : request.originationFeePct(),
                request.minAmount(), request.maxAmount(), request.maxVehicleAgeYears(),
                request.minEmploymentMonths(), request.active() == null || request.active(),
                blankToNull(request.notes()));
    }

    static ProductView product(LoanProduct p, Bank bank) {
        return new ProductView(p.getId(), p.getBankId(), bank == null ? null : bank.getName(), p.getName(),
                p.getCurrency(), p.getAnnualRate(), p.getRateType(), p.getMinDownPaymentPct(), p.getMinTermMonths(),
                p.getMaxTermMonths(), p.getMaxDebtRatioPct(), p.getOriginationFeePct(), p.getMinAmount(),
                p.getMaxAmount(), p.getMaxVehicleAgeYears(), p.getMinEmploymentMonths(), p.isActive(), p.getNotes());
    }

    static ProfileView profile(BuyerProfile p) {
        BigDecimal free = p.totalIncome().subtract(p.getMonthlyExpenses()).subtract(p.getMonthlyDebtPayments());
        return new ProfileView(p.getCurrency(), p.getNetMonthlyIncome(), p.getOtherMonthlyIncome(),
                p.getMonthlyExpenses(), p.getMonthlyDebtPayments(), p.getEmploymentType(), p.getEmploymentMonths(),
                p.totalIncome(), free, p.getUpdatedAt());
    }

    static ApplicationView application(CreditApplication a, String bankName, String productName) {
        return new ApplicationView(a.getId(), a.getListingId(), a.getBankId(), bankName, productName,
                a.getVehicleTitle(), a.getVehicleYear(), a.getCurrency(), a.getVehiclePrice(), a.getDownPayment(),
                a.getLoanAmount(), a.getTermMonths(), a.getAnnualRate(), a.getMonthlyPayment(), a.getDebtRatioPct(),
                a.getCapacity(), a.getStatus(), a.getBankNote(), a.getOfferedRate(), a.getOfferedTermMonths(),
                a.getOfferedAmount(), a.getSentAt(), a.getDecidedAt());
    }

    static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
