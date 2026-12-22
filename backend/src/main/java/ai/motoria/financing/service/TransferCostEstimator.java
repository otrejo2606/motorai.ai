package ai.motoria.financing.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.financing.domain.TransferTariff;
import ai.motoria.financing.domain.TransferTariff.Bracket;
import ai.motoria.financing.domain.TransferTariff.Breakdown;
import ai.motoria.financing.domain.TransferTariffVersion;
import ai.motoria.financing.dto.ComparisonViews.BracketView;
import ai.motoria.financing.dto.ComparisonViews.TransferTariffRequest;
import ai.motoria.financing.dto.ComparisonViews.TransferTariffView;
import ai.motoria.financing.exception.FinancingErrorCodes;
import ai.motoria.financing.repository.TransferTariffRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Estimated cost of transferring a used car (add-comparador-credito D4): notary fees by the reference tariff of the
 * Colegio de Abogados (Decreto 41457-JP arts. 74 and 82, reformed by 43704-JP-MEIC) plus VAT, the transfer tax and the
 * registry fees and stamps, all from the tariff version in force that the backoffice keeps. Reusable by other modules
 * (notary, listing) through {@link #estimate}. An estimate: the notary may charge differently.
 */
@ApplicationScoped
public class TransferCostEstimator {

    @Inject
    TransferTariffRepository repository;

    /** The estimate in colones, or empty when no tariff is in force. */
    @Transactional
    public Optional<Estimate> estimate(BigDecimal priceCrc, BigDecimal fiscalValueCrc) {
        LocalDate today = LocalDate.now(CreditStudyService.COSTA_RICA);
        return repository.inForce(today).map(version -> {
            TransferTariff tariff = version.tariff();
            return new Estimate(tariff.estimate(priceCrc, fiscalValueCrc), tariff.validFrom(), tariff.source());
        });
    }

    public record Estimate(Breakdown breakdown, LocalDate validFrom, String source) {
    }

    // ---------- backoffice ----------

    @Transactional
    public List<TransferTariffView> versions() {
        LocalDate today = LocalDate.now(CreditStudyService.COSTA_RICA);
        UUID current = repository.inForce(today).map(TransferTariffVersion::getId).orElse(null);
        return repository.all().stream().map(version -> view(version, version.getId().equals(current))).toList();
    }

    /** Saves the version that starts on {@code validFrom} (a new one, or replaces the one of that day). */
    @Transactional
    @Audited
    public TransferTariffView save(TransferTariffRequest request) {
        List<Bracket> brackets = request.brackets().stream().map(b -> new Bracket(b.upTo(), b.pct())).toList();
        String problem = TransferTariff.problem(brackets);
        if (problem != null) {
            throw new BusinessRuleException(FinancingErrorCodes.TRANSFER_TARIFF_INVALID, problem);
        }
        TransferTariff tariff = new TransferTariff(request.validFrom(), request.source().trim(), brackets,
                request.minFee(), request.vatPct(), request.transferTaxPct(), zero(request.registryPct()),
                zero(request.registryFixed()), zero(request.stampsFixed()));
        String notes = FinancingViewMapper.blankToNull(request.notes());
        TransferTariffVersion version = repository.startingOn(request.validFrom()).orElse(null);
        if (version == null) {
            version = TransferTariffVersion.of(tariff, notes);
            repository.persist(version);
        } else {
            version.update(tariff, notes);
        }
        repository.flush();
        UUID current = repository.inForce(LocalDate.now(CreditStudyService.COSTA_RICA))
                .map(TransferTariffVersion::getId).orElse(null);
        return view(version, version.getId().equals(current));
    }

    private static TransferTariffView view(TransferTariffVersion version, boolean current) {
        TransferTariff t = version.tariff();
        return new TransferTariffView(version.getId(), t.validFrom(), t.source(),
                t.brackets().stream().map(b -> new BracketView(b.upTo(), b.pct())).toList(), t.minFee(), t.vatPct(),
                t.transferTaxPct(), t.registryPct(), t.registryFixed(), t.stampsFixed(), version.getNotes(), current,
                version.getUpdatedAt());
    }

    private static BigDecimal zero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
