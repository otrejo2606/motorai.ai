package ai.motoria.inspection.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.persistence.UniqueViolations;
import ai.motoria.inspection.domain.ChecklistItem;
import ai.motoria.inspection.dto.InspectionRequests;
import ai.motoria.inspection.dto.InspectionViews;
import ai.motoria.inspection.exception.InspectionErrorCodes;
import ai.motoria.inspection.mapper.InspectionMapper;
import ai.motoria.inspection.repository.ChecklistItemRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Configurable mechanical checklist per country (red-aliados "Revision fisica complementaria"); ADMIN edits it.
 */
@ApplicationScoped
public class ChecklistService {

    private static final Pattern COUNTRY = Pattern.compile("[A-Z]{2}");
    private static final Pattern CODE = Pattern.compile("[A-Z_]{2,40}");

    @Inject
    ChecklistItemRepository checklistItemRepository;

    @Inject
    InspectionMapper inspectionMapper;

    @Transactional
    public List<InspectionViews.ChecklistItem> list(String countryCode, boolean includeInactive) {
        String country = country(countryCode);
        List<ChecklistItem> items = includeInactive ? checklistItemRepository.listAll(country)
                : checklistItemRepository.listActive(country);
        return items.stream().map(inspectionMapper::toView).toList();
    }

    @Audited
    @Transactional
    public InspectionViews.ChecklistItem upsert(String countryCode, String code,
                                                InspectionRequests.UpdateChecklistItem request) {
        String country = country(countryCode);
        String itemCode = code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
        if (!CODE.matcher(itemCode).matches()) {
            throw new InvalidRequestException(InspectionErrorCodes.INSPECTION_CHECKLIST_INVALID, "Invalid item code");
        }
        ChecklistItem item = checklistItemRepository.findByCountryAndCode(country, itemCode).orElse(null);
        boolean created = item == null;
        if (created) {
            item = ChecklistItem.create(country, itemCode);
        }
        item.update(request.category(), request.required(), request.order(), request.labelKey(), request.failEffect(),
                request.active());
        if (created) {
            checklistItemRepository.persist(item);
        }
        try {
            checklistItemRepository.flush();
        } catch (PersistenceException exception) {
            if (UniqueViolations.isUniqueViolation(exception)) {
                throw new InvalidStateException(InspectionErrorCodes.INSPECTION_CHECKLIST_INVALID,
                        "The item was created at the same time; reload and try again");
            }
            throw exception;
        }
        return inspectionMapper.toView(item);
    }

    private static String country(String countryCode) {
        String country = countryCode == null ? "CR" : countryCode.trim().toUpperCase(Locale.ROOT);
        if (!COUNTRY.matcher(country).matches()) {
            throw new InvalidRequestException(InspectionErrorCodes.INSPECTION_CHECKLIST_INVALID, "Invalid country code");
        }
        return country;
    }
}
