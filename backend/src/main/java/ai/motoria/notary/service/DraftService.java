package ai.motoria.notary.service;

import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.ListingSalePort;
import ai.motoria.common.port.ListingSaleSnapshot;
import ai.motoria.common.port.MediaPort;
import ai.motoria.common.port.MediaReadUrl;
import ai.motoria.common.port.NotarialIdentityPort;
import ai.motoria.common.port.NotarialIdentityPort.NotarialIdentity;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.notary.domain.CaseAction;
import ai.motoria.notary.domain.DeedDraft;
import ai.motoria.notary.domain.DeedTemplate;
import ai.motoria.notary.domain.DeedText;
import ai.motoria.notary.domain.DraftAcceptance;
import ai.motoria.notary.domain.DraftOtp;
import ai.motoria.notary.domain.NotaryApplication;
import ai.motoria.notary.domain.TextDiff;
import ai.motoria.notary.domain.TransferParty;
import ai.motoria.notary.domain.TransferPartyInvite;
import ai.motoria.notary.domain.TransferRequest;
import ai.motoria.notary.exception.TransferErrorCodes;
import ai.motoria.notary.integration.DraftPdfRenderer;
import ai.motoria.notary.repository.DeedDraftRepository;
import ai.motoria.notary.repository.DeedTemplateRepository;
import ai.motoria.notary.repository.DraftAcceptanceRepository;
import ai.motoria.notary.repository.DraftOtpRepository;
import ai.motoria.notary.repository.NotaryApplicationRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Versions of the draft of the deed (add-modulo-notarios D8): generation from a template with the data of the file,
 * new immutable versions with their PDF and SHA-256, sending a version to the parties (which invalidates the earlier
 * acceptances and open codes) and the diff between versions. Callers hold the transaction and the access check.
 */
@ApplicationScoped
public class DraftService {

    private static final DateTimeFormatter LONG_DATE = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy",
            Locale.forLanguageTag("es-CR"));

    @Inject
    DeedDraftRepository draftRepository;

    @Inject
    DeedTemplateRepository templateRepository;

    @Inject
    DraftAcceptanceRepository acceptanceRepository;

    @Inject
    DraftOtpRepository otpRepository;

    @Inject
    NotaryApplicationRepository applicationRepository;

    @Inject
    ListingSalePort listingSalePort;

    @Inject
    VehicleRegistryPort vehicleRegistryPort;

    @Inject
    NotarialIdentityPort identityPort;

    @Inject
    MediaPort mediaPort;

    @Inject
    DraftPdfRenderer pdfRenderer;

    @Inject
    NotarySettings settings;

    @Inject
    CaseEventLog eventLog;

    @Inject
    CaseParties caseParties;

    /** Text of a template filled with the file data; parties without consent in force stay as pending data. */
    public String generate(TransferRequest transfer, UUID templateId, UUID notaryUserId) {
        DeedTemplate template = templateRepository.findByIdOptional(templateId)
                .filter(found -> found.isActive() && found.getCountryCode().equals(transfer.getCountryCode()))
                .filter(found -> found.isGlobal() || found.getOwnerUserId().equals(notaryUserId))
                .orElseThrow(() -> new NotFoundException(TransferErrorCodes.CASE_TEMPLATE_NOT_FOUND,
                        "Template not found"));
        return DeedText.render(template.getBody(), values(transfer));
    }

    /** Values of the template variables for this file. */
    public Map<String, String> values(TransferRequest transfer) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("expediente.numero", transfer.getCaseNumber());
        values.put("fecha", LONG_DATE.format(settings.today()));
        if (transfer.getNotaryApplicationId() != null) {
            applicationRepository.findByIdOptional(transfer.getNotaryApplicationId()).ifPresent(notary -> {
                values.put("notaria.nombre", notary.getFullName());
                values.put("notaria.oficina", notary.getOfficeName());
                values.put("notaria.provincia", provinceName(notary));
            });
        }
        String version = settings.transferConsentVersion();
        if (transfer.isExternal()) {
            return externalValues(transfer, values, version);
        }
        party(values, "vendedor", transfer.hasConsent(TransferParty.SELLER, version)
                ? identityPort.findForDeed(transfer.getSellerId()) : Optional.empty());
        party(values, "comprador", transfer.hasConsent(TransferParty.BUYER, version)
                ? identityPort.findForDeed(transfer.getBuyerId()) : Optional.empty());
        Optional<ListingSaleSnapshot> sale = listingSalePort.findSale(transfer.getListingId());
        Optional<VehicleSnapshot> vehicle = vehicleRegistryPort.findVehicle(transfer.getVehicleId());
        values.put("vehiculo.placa", vehicle.map(VehicleSnapshot::plate).orElse(null));
        values.put("vehiculo.marca", vehicle.flatMap(v -> v.attribute("BRAND"))
                .orElse(sale.map(ListingSaleSnapshot::brand).orElse(null)));
        values.put("vehiculo.estilo", vehicle.flatMap(v -> v.attribute("STYLE"))
                .orElse(sale.map(ListingSaleSnapshot::model).orElse(null)));
        values.put("vehiculo.modelo", sale.map(ListingSaleSnapshot::model).orElse(null));
        values.put("vehiculo.anio", vehicle.flatMap(v -> v.attribute("YEAR"))
                .orElse(sale.map(s -> s.modelYear() == null ? null : String.valueOf(s.modelYear())).orElse(null)));
        values.put("vehiculo.vin", vehicle.flatMap(v -> v.attribute("VIN")).orElse(null));
        values.put("vehiculo.motor", vehicle.flatMap(v -> v.attribute("ENGINE_NUMBER")).orElse(null));
        values.put("vehiculo.color", vehicle.flatMap(v -> v.attribute("COLOR")).orElse(null));
        values.put("precio.numero", DeedText.colones(transfer.priceForDeed()));
        values.put("precio.letras", DeedText.colonesInWords(transfer.priceForDeed()));
        values.put("valor_fiscal.numero", DeedText.colones(transfer.getFiscalValue()));
        values.put("forma_de_pago", null);
        return values;
    }

    /**
     * add-tramite-notarial-externo: the parties and the vehicle are what the notary declared (a party that entered the
     * file and has no consent in force stays as pending data). VIN, engine and colour are not known: the notary fills
     * them in from the certification of the Registro.
     */
    private Map<String, String> externalValues(TransferRequest transfer, Map<String, String> values, String version) {
        externalParty(values, "vendedor", transfer, TransferParty.SELLER, version);
        externalParty(values, "comprador", transfer, TransferParty.BUYER, version);
        values.put("vehiculo.placa", transfer.getExternalPlate());
        values.put("vehiculo.marca", transfer.getExternalBrand());
        values.put("vehiculo.estilo", transfer.getExternalModel());
        values.put("vehiculo.modelo", transfer.getExternalModel());
        values.put("vehiculo.anio", transfer.getExternalYear() == null ? null
                : String.valueOf(transfer.getExternalYear()));
        values.put("vehiculo.vin", null);
        values.put("vehiculo.motor", null);
        values.put("vehiculo.color", null);
        // The deed is in colones: a price declared in dollars waits for the price the notary agrees in colones.
        java.math.BigDecimal price = "CRC".equals(transfer.getListingCurrency()) ? transfer.priceForDeed()
                : transfer.getAgreedPrice();
        values.put("precio.numero", DeedText.colones(price));
        values.put("precio.letras", DeedText.colonesInWords(price));
        values.put("valor_fiscal.numero", DeedText.colones(transfer.getFiscalValue()));
        values.put("forma_de_pago", null);
        return values;
    }

    private void externalParty(Map<String, String> values, String prefix, TransferRequest transfer,
                               TransferParty party, String version) {
        Optional<TransferPartyInvite> declared = CaseParties.visibleToNotary(transfer, party, version)
                ? caseParties.declared(transfer, party) : Optional.empty();
        values.put(prefix + ".nombre", declared.map(TransferPartyInvite::getFullName).orElse(null));
        values.put(prefix + ".tipo_identificacion", declared.map(found -> idTypeName(found.getIdType())).orElse(null));
        values.put(prefix + ".cedula", declared.map(caseParties::idNumber).orElse(null));
    }

    private static void party(Map<String, String> values, String prefix, Optional<NotarialIdentity> identity) {
        values.put(prefix + ".nombre", identity.map(NotarialIdentity::fullName).orElse(null));
        values.put(prefix + ".tipo_identificacion", identity.map(found -> idTypeName(found.idType())).orElse(null));
        values.put(prefix + ".cedula", identity.map(NotarialIdentity::idNumber).orElse(null));
    }

    static String idTypeName(String idType) {
        if (idType == null) {
            return null;
        }
        return switch (idType) {
            case "NATIONAL_ID" -> "cédula de identidad";
            case "RESIDENT_ID" -> "documento de identidad de residente (DIMEX)";
            case "PASSPORT" -> "pasaporte";
            default -> "documento de identidad";
        };
    }

    private static String provinceName(NotaryApplication notary) {
        if (notary.getOfficeProvince() == null) {
            return null;
        }
        return switch (notary.getOfficeProvince()) {
            case SAN_JOSE -> "San José";
            case ALAJUELA -> "Alajuela";
            case CARTAGO -> "Cartago";
            case HEREDIA -> "Heredia";
            case GUANACASTE -> "Guanacaste";
            case PUNTARENAS -> "Puntarenas";
            case LIMON -> "Limón";
        };
    }

    /** A new immutable version: validates the text, renders its PDF, stores it privately and logs it. */
    public DeedDraft newVersion(TransferRequest transfer, String body, UUID templateId, String changeNote,
                                String actor, String role) {
        List<String> problems = DeedText.problems(body);
        if (!problems.isEmpty()) {
            throw new InvalidRequestException(TransferErrorCodes.CASE_DRAFT_INVALID,
                    "The draft is not valid: " + String.join("; ", problems));
        }
        Optional<DeedDraft> latest = draftRepository.findLatest(transfer.getId());
        if (latest.isPresent() && latest.get().getBody().equals(body)) {
            return latest.get();
        }
        transfer.startDrafting(actor, Instant.now());
        int version = latest.map(found -> found.getVersion() + 1).orElse(1);
        byte[] pdf = pdfRenderer.render(transfer.getCaseNumber(), version, body);
        String key = "generated/notary-drafts/" + transfer.getId() + "/v" + version + ".pdf";
        mediaPort.storeGeneratedFile(key, pdf, "application/pdf");
        DeedDraft draft = DeedDraft.create(transfer.getId(), version, body, templateId, changeNote, key, sha256(pdf),
                pdf.length);
        draftRepository.persist(draft);
        eventLog.record(transfer, actor, role, CaseAction.DRAFT_VERSION_CREATED,
                "Versión " + version + (draft.getChangeNote() == null ? "" : ": " + draft.getChangeNote()));
        return draft;
    }

    /**
     * Sends a version to the parties. Every acceptance of another version and every open code stop counting: the
     * parties must accept the new text. Sending again the version already under review (or already accepted by both)
     * changes nothing: the acceptances stay and the file does not go back to the review.
     *
     * @return false when nothing changed (the version was already sent)
     */
    public boolean send(TransferRequest transfer, int version, String actor, String role) {
        DeedDraft draft = find(transfer, version);
        if (java.util.Objects.equals(transfer.getReviewVersion(), draft.getVersion())
                && (transfer.getStatus() == ai.motoria.notary.domain.TransferStatus.PARTIES_REVIEW
                || transfer.getStatus() == ai.motoria.notary.domain.TransferStatus.FEES_PENDING)) {
            return false;
        }
        Instant now = Instant.now();
        transfer.sendForReview(draft.getVersion(), actor, now);
        int invalidated = 0;
        for (DraftAcceptance acceptance : acceptanceRepository.listValid(transfer.getId())) {
            if (acceptance.getDraftVersion() != draft.getVersion()) {
                acceptance.invalidate(now);
                invalidated++;
            }
        }
        for (DraftOtp otp : otpRepository.listOpen(transfer.getId())) {
            if (otp.getDraftVersion() != draft.getVersion()) {
                otp.close(now);
            }
        }
        eventLog.record(transfer, actor, role, CaseAction.DRAFT_SENT, "Versión " + draft.getVersion());
        if (invalidated > 0) {
            eventLog.record(transfer, actor, role, CaseAction.ACCEPTANCES_INVALIDATED,
                    invalidated + " aceptación(es) de versiones anteriores");
        }
        return true;
    }

    /**
     * Reassigning the notary, or a change of the amounts or of who pays, invalidates the acceptances: the parties must
     * accept again.
     *
     * @return how many acceptances stopped counting
     */
    public int invalidateAll(TransferRequest transfer, Instant now) {
        List<DraftAcceptance> valid = acceptanceRepository.listValid(transfer.getId());
        valid.forEach(acceptance -> acceptance.invalidate(now));
        otpRepository.listOpen(transfer.getId()).forEach(otp -> otp.close(now));
        return valid.size();
    }

    public DeedDraft find(TransferRequest transfer, int version) {
        return draftRepository.findVersion(transfer.getId(), version)
                .orElseThrow(() -> new NotFoundException(TransferErrorCodes.CASE_DRAFT_NOT_FOUND, "Draft not found"));
    }

    public List<TextDiff.Part> diff(TransferRequest transfer, int from, int to) {
        return TextDiff.diff(find(transfer, from).getBody(), find(transfer, to).getBody());
    }

    /** Short-lived URL of the PDF of a version, logged as a download. */
    public MediaReadUrl pdfUrl(TransferRequest transfer, int version, String actor, String role) {
        DeedDraft draft = find(transfer, version);
        eventLog.record(transfer, actor, role, CaseAction.DOWNLOADED_DRAFT, "Versión " + version);
        ensureStored(transfer, draft);
        return mediaPort.generatedFileReadUrl(draft.getPdfKey());
    }

    /**
     * The PDF is rendered deterministically from the immutable body: if the stored copy is missing (a restored
     * database, a seeded demo) it is rendered again and stored only when its SHA-256 matches the recorded one.
     */
    void ensureStored(TransferRequest transfer, DeedDraft draft) {
        try {
            mediaPort.readGeneratedFile(draft.getPdfKey(), draft.getPdfSize() + 1L);
            return;
        } catch (RuntimeException missing) {
            // Rendered again below.
        }
        byte[] pdf = pdfRenderer.render(transfer.getCaseNumber(), draft.getVersion(), draft.getBody());
        if (!sha256(pdf).equals(draft.getPdfSha256())) {
            Log.warnv("notary.draft.pdf-mismatch transfer={0} version={1}", transfer.getId(), draft.getVersion());
            return;
        }
        mediaPort.storeGeneratedFile(draft.getPdfKey(), pdf, "application/pdf");
    }

    public static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    static String sha256(String text) {
        return sha256(text.getBytes(StandardCharsets.UTF_8));
    }
}
