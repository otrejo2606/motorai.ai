package ai.motoria.inspection.service;

import ai.motoria.inspection.domain.TiveCardParser;
import ai.motoria.inspection.domain.TiveData;
import ai.motoria.inspection.domain.TiveEffect;
import ai.motoria.inspection.domain.TivePolicy;
import ai.motoria.inspection.repository.TiveCardRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * What the confirmed TIVE card of a listing says to the seal (add-lectura-tive-dekra, design D6): the codes of the
 * defects whose rating suspends it (MUY GRAVE by default). They travel as mechanical risks («TIVE_8.3» becomes
 * «MECHANICAL_TIVE_8.3»), so the existing MECHANICAL_RISK reason is reused, not duplicated.
 */
@ApplicationScoped
public class TiveSealSignals {

    /** Prefix of a defect of the TIVE card among the critical codes of the seal. */
    public static final String TIVE_PREFIX = "TIVE_";

    @Inject
    TiveCardRepository repository;

    @Inject
    TiveSettings settings;

    @Inject
    ObjectMapper objectMapper;

    public List<String> criticalCodes(UUID listingId) {
        return repository.findConfirmed(listingId).map(card -> {
            try {
                return criticalCodes(objectMapper.readValue(card.getConfirmed(), TiveData.class), settings.policy());
            } catch (JsonProcessingException | IllegalArgumentException exception) {
                Log.warnv("inspection.tive.unreadable card={0}", card.getId());
                return List.<String>of();
            }
        }).orElse(List.of());
    }

    static List<String> criticalCodes(TiveData data, TivePolicy.Settings policy) {
        Set<String> codes = new LinkedHashSet<>();
        for (TiveData.Defect defect : data.defects()) {
            if (policy.effect(defect.rating()) == TiveEffect.SUSPEND_SEAL) {
                String code = TiveCardParser.text(defect.code(), 12);
                codes.add(TIVE_PREFIX + (code == null ? "DEFECT" : code.replaceAll("[^0-9A-Za-z.]", "")));
            }
        }
        return new ArrayList<>(codes);
    }
}
