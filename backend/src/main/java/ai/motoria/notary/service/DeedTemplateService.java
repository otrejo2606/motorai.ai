package ai.motoria.notary.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.notary.domain.DeedTemplate;
import ai.motoria.notary.domain.DeedText;
import ai.motoria.notary.dto.NotaryCaseDtos.TemplateRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.TemplateView;
import ai.motoria.notary.exception.TransferErrorCodes;
import ai.motoria.notary.repository.DeedTemplateRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Templates of deeds (add-modulo-notarios D8): the backoffice keeps the global ones; each notary may keep their own and
 * read the global ones. The demo template is an example written by Motoria that a notary must validate.
 */
@ApplicationScoped
public class DeedTemplateService {

    @Inject
    DeedTemplateRepository templateRepository;

    @Inject
    NotarySettings settings;

    @Inject
    CurrentUser currentUser;

    @Transactional
    public List<TemplateView> forNotary() {
        UUID me = currentUser.id();
        return templateRepository.listVisibleTo(settings.country(), me).stream().map(t -> view(t, me)).toList();
    }

    @Transactional
    public List<TemplateView> global() {
        return templateRepository.listGlobal(settings.country()).stream().map(t -> view(t, null)).toList();
    }

    @Audited
    @Transactional
    public TemplateView create(TemplateRequest request, boolean global) {
        validate(request);
        UUID owner = global ? null : currentUser.id();
        DeedTemplate template = DeedTemplate.create(settings.country(), request.name().trim(),
                blankToNull(request.description()), request.body(), owner);
        if (Boolean.FALSE.equals(request.active())) {
            template.update(template.getName(), template.getDescription(), template.getBody(), false);
        }
        templateRepository.persist(template);
        return view(template, owner);
    }

    /** A notary edits only their own templates; the backoffice only the global ones. */
    @Audited
    @Transactional
    public TemplateView update(UUID templateId, TemplateRequest request, boolean global) {
        validate(request);
        UUID me = global ? null : currentUser.id();
        DeedTemplate template = templateRepository.findByIdOptional(templateId)
                .filter(found -> global ? found.isGlobal() : me.equals(found.getOwnerUserId()))
                .orElseThrow(() -> new NotFoundException(TransferErrorCodes.CASE_TEMPLATE_NOT_FOUND,
                        "Template not found"));
        template.update(request.name().trim(), blankToNull(request.description()), request.body(),
                request.active() == null || request.active());
        return view(template, me);
    }

    private static void validate(TemplateRequest request) {
        List<String> problems = DeedText.problems(request.body());
        if (!problems.isEmpty()) {
            throw new InvalidRequestException(TransferErrorCodes.CASE_TEMPLATE_INVALID,
                    "The template is not valid: " + String.join("; ", problems));
        }
    }

    private static TemplateView view(DeedTemplate template, UUID viewer) {
        return new TemplateView(template.getId(), template.getName(), template.getDescription(), template.getBody(),
                template.isGlobal(), template.isActive(), template.getRevision(),
                viewer != null && viewer.equals(template.getOwnerUserId()), template.getUpdatedAt());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
