package ai.motoria.financing.service;

import ai.motoria.common.port.TransferCostPort;
import ai.motoria.financing.domain.TransferTariff;
import ai.motoria.financing.domain.TransferTariff.Breakdown;
import ai.motoria.financing.repository.TransferTariffRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

/**
 * The single estimate of the transfer expenses (add-comparador-credito D4, add-modulo-notarios D7): the tariff version in
 * force that the backoffice keeps in financing ({@code /admin/financing/transfer-tariffs}). The notary module only adds
 * the per-file fee adjustment with its reason.
 */
@ApplicationScoped
public class FinancingTransferCostAdapter implements TransferCostPort {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    @Inject
    TransferTariffRepository repository;

    @Override
    @Transactional
    public TransferCostQuote quote(String countryCode, BigDecimal price, BigDecimal fiscalValue,
                                   BigDecimal feeOverride) {
        if (price == null && fiscalValue == null) {
            return null;
        }
        return repository.inForce(LocalDate.now(CreditStudyService.COSTA_RICA))
                .map(version -> quote(version.tariff(), price, fiscalValue, feeOverride))
                .orElse(null);
    }

    /** Pure: the tariff's breakdown, with the notary's fees in place of the reference ones when adjusted. */
    public static TransferCostQuote quote(TransferTariff tariff, BigDecimal price, BigDecimal fiscalValue,
                                          BigDecimal feeOverride) {
        BigDecimal priceOrFiscal = price != null ? price : fiscalValue;
        Breakdown breakdown = tariff.estimate(priceOrFiscal, fiscalValue);
        BigDecimal reference = whole(breakdown.notaryFees());
        BigDecimal fees = feeOverride == null ? reference : whole(feeOverride);
        BigDecimal vat = whole(fees.multiply(tariff.vatPct()).divide(HUNDRED, 2, RoundingMode.HALF_UP));
        BigDecimal tax = whole(breakdown.transferTax());
        BigDecimal registry = whole(breakdown.registryAndStamps());
        BigDecimal total = fees.add(vat).add(tax).add(registry);
        return new TransferCostQuote(whole(breakdown.base()), reference, fees, tariff.vatPct(), vat,
                tariff.transferTaxPct(), tax, registry, total, tariff.source());
    }

    private static BigDecimal whole(BigDecimal value) {
        return value.setScale(0, RoundingMode.HALF_UP);
    }
}
