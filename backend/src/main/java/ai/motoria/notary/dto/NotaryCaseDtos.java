package ai.motoria.notary.dto;

import ai.motoria.notary.domain.FiscalPriceCheck;
import ai.motoria.common.domain.TransferCostPayer;
import ai.motoria.notary.domain.CaseDocumentType;
import ai.motoria.notary.domain.CaseStage;
import ai.motoria.notary.domain.CheckKind;
import ai.motoria.notary.domain.CheckStatus;
import ai.motoria.notary.domain.OtpChannel;
import ai.motoria.notary.domain.SigningMode;
import ai.motoria.notary.domain.TextDiff;
import ai.motoria.notary.domain.TransferOrigin;
import ai.motoria.notary.domain.TransferStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Requests and views of the notarial file (add-modulo-notarios). {@code viewerRole} is SELLER, BUYER, NOTARY or MOTORIA;
 * what each one sees is decided by {@code CaseViews}.
 */
public final class NotaryCaseDtos {

    private NotaryCaseDtos() {
    }

    // Views -------------------------------------------------------------------------------------------------------

    /**
     * @param origin        LISTING or EXTERNAL (add-tramite-notarial-externo)
     * @param partiesLinked how many of the two parties entered the file with their account (always 2 for LISTING)
     */
    public record CaseSummary(UUID id, String caseNumber, String title, String plate, TransferStatus status,
                              CaseStage stage, Instant scheduledAt, int acceptedCount, Integer reviewVersion,
                              long openChangeRequests, long documentsToReview, String sellerName, String buyerName,
                              String notaryName, Instant statusChangedAt, Instant createdAt, TransferOrigin origin,
                              int partiesLinked) {
    }

    /**
     * @param origin  LISTING or EXTERNAL. An EXTERNAL file is of a vehicle that was not sold through Motoria: its data
     *                is what the notary declared and nothing of it carries Motoria's seal or certification
     * @param invites the invitations of an EXTERNAL file, only for its notary and the backoffice (empty otherwise)
     */
    public record CaseDetail(UUID id, String caseNumber, String title, TransferStatus status, CaseStage stage,
                             String viewerRole, Instant createdAt, Instant statusChangedAt, String cancellationReason,
                             VehicleView vehicle, PartyView seller, PartyView buyer, TransferNotaryResponse notary,
                             TermsView terms, List<CheckView> checks, List<DocumentView> documents,
                             List<CaseDocumentType> requiredDocuments, DraftView draft, AcceptanceView acceptance,
                             FeesView fees, SigningView signing, RegistryView registry,
                             List<ChangeRequestView> changeRequests, long eventCount, List<String> actions,
                             TransferOrigin origin, List<InviteView> invites) {
    }

    /**
     * Invitation of a party of an EXTERNAL file. {@code state}: PENDING, EXPIRED or LINKED. The e-mail and the phone
     * are the ones the notary declared.
     */
    public record InviteView(String party, String state, String email, String phone, Instant lastSentAt,
                             Instant expiresAt, int sendsLeft, Instant linkedAt) {
    }

    /**
     * The link of an invitation, shown to the notary only in the answer that creates it (Motoria keeps its hash, not
     * the link). {@code emailed}: Motoria also sent it to the party's e-mail.
     */
    public record InviteLink(String party, String url, Instant expiresAt, boolean emailed) {
    }

    public record ExternalCaseCreated(UUID id, String caseNumber, List<InviteLink> invites) {
    }

    /**
     * What a person sees of an invitation before accepting it. {@code state}: OPEN, or LINKED when this same account
     * already used it ({@code transferId} is then the file to open). No identity number in clear, no contact data.
     */
    public record InvitePreview(String state, UUID transferId, String caseNumber, String party, String invitedName,
                                String maskedIdNumber, String notaryName, String officeName, String plate,
                                String brand, String model, Integer year, String consentVersion, Instant expiresAt) {
    }

    public record InviteAccepted(UUID transferId, String party) {
    }

    public record VehicleView(String plate, String brand, String style, String model, String year, String vin,
                              String color, BigDecimal listingPrice, String listingCurrency) {
    }

    /**
     * @param linked   the party has an account in the file (always true for LISTING; false for a party of an EXTERNAL
     *                 file that has not accepted the invitation: its data is then what the notary declared)
     * @param idNumber full number only for the notary (with the party's consent) and the backoffice; the other party
     *                 and the party itself see it masked
     */
    public record PartyView(String role, String fullName, String idType, String idNumber, boolean identityVerified,
                            boolean consentInForce, TransferContactResponse contact, boolean linked) {
    }

    /**
     * {@code feeReviewStatus}: PENDING while fees outside the range of the tariff wait for the backoffice.
     * {@code fiscalCheck}: notice of an agreed price far below the fiscal value (add-valor-fiscal-estadisticas), only for
     * the notary and the backoffice; null for the parties or without both amounts.
     */
    public record TermsView(BigDecimal agreedPrice, BigDecimal fiscalValue, TransferCostPayer costPayer,
                            BigDecimal feeOverride, String feeOverrideReason, String feeReviewStatus,
                            String feeReviewNote, FiscalPriceCheck fiscalCheck) {
    }

    public record CheckView(CheckKind kind, CheckStatus status, String source, String detail, UUID evidenceDocumentId,
                            Instant checkedAt) {
    }

    public record DocumentView(UUID id, CaseDocumentType type, String party, String reviewStatus,
                               String rejectionReason, Instant uploadedAt, Instant reviewedAt, boolean mine) {
    }

    public record DraftVersionView(int version, Instant createdAt, String changeNote, String pdfSha256, int pdfSize,
                                   boolean sent) {
    }

    /**
     * @param body for the notary the latest version; for the parties the version under review (null before sending)
     */
    public record DraftView(Integer latestVersion, Integer reviewVersion, Instant reviewSentAt, String body,
                            Integer bodyVersion, List<String> pendingFields, List<DraftVersionView> versions,
                            boolean editable) {
    }

    public record PartyAcceptanceView(String party, String state, Instant at, OtpChannel channel,
                                      String maskedDestination, String pdfSha256, String comment) {
    }

    /** {@code code}: the caller's open code challenge (party only). */
    public record AcceptanceView(Integer version, String pdfSha256, List<PartyAcceptanceView> parties,
                                 CodeChallengeView code, List<OtpChannel> channels, List<ChannelOption> options) {
    }

    public record ChannelOption(OtpChannel channel, String maskedDestination) {
    }

    public record CodeChallengeView(OtpChannel channel, String maskedDestination, Instant expiresAt,
                                    int remainingAttempts, int remainingSends) {
    }

    /**
     * @param status         DUE, PENDING, PAID; for a cancelled file REFUNDED, HELD (notary fees kept until the
     *                       backoffice decides) or RETAINED (kept for the notary)
     * @param feeChargeId    the online share it refers to (backoffice decisions), or null
     * @param retainedAmount notary fees held or retained from a cancelled file
     */
    public record FeeShareView(String party, BigDecimal amount, String status, UUID feeChargeId,
                               BigDecimal retainedAmount) {
    }

    public record FeesView(BigDecimal base, BigDecimal referenceFees, BigDecimal notaryFees, BigDecimal vatPct,
                           BigDecimal vat, BigDecimal transferTaxPct, BigDecimal transferTax,
                           BigDecimal registryAndStamps, BigDecimal total, String currency, TransferCostPayer payer,
                           String feeOverrideReason, String source, List<FeeShareView> shares, BigDecimal myShare,
                           Instant paidAt, String paidVia, String invoiceNumber) {
    }

    public record SigningView(SigningMode mode, Instant scheduledAt, String place, String deedNumber,
                              String protocolRef, LocalDate signedOn, boolean digitalAvailable) {
    }

    public record RegistryView(String presentationNumber, LocalDate presentedOn, String defects,
                               LocalDate defectNotedOn, LocalDate registeredOn) {
    }

    public record ChangeRequestView(UUID id, int version, String party, String comment, Instant createdAt,
                                    Instant resolvedAt, String resolution) {
    }

    public record EventView(Instant occurredAt, String actorRole, String action, String detail, boolean mine) {
    }

    public record DiffView(int from, int to, List<TextDiff.Part> parts) {
    }

    public record UrlView(String url, Instant expiresAt) {
    }

    public record CheckoutView(UUID chargeId, String checkoutUrl, BigDecimal amount, String currency) {
    }

    public record TemplateView(UUID id, String name, String description, String body, boolean global, boolean active,
                               int revision, boolean mine, Instant updatedAt) {
    }

    public record TemplateVariablesView(List<String> variables) {
    }

    // Requests ----------------------------------------------------------------------------------------------------

    public record TermsRequest(@PositiveOrZero @Digits(integer = 16, fraction = 2) BigDecimal agreedPrice,
                               @PositiveOrZero @Digits(integer = 16, fraction = 2) BigDecimal fiscalValue,
                               TransferCostPayer costPayer,
                               @PositiveOrZero @Digits(integer = 13, fraction = 2) BigDecimal feeOverride,
                               @Size(max = 500) String feeOverrideReason) {
    }

    public record CheckRequest(@NotNull CheckStatus status, @Size(max = 300) String detail, UUID evidenceDocumentId) {
    }

    public record DocumentRequest(@NotNull CaseDocumentType type, @Pattern(regexp = "SELLER|BUYER|NOTARY") String party,
                                  @NotNull UUID mediaId) {
    }

    public record ReviewDocumentRequest(boolean approved, @Size(max = 500) String reason) {
    }

    public record GenerateDraftRequest(@NotNull UUID templateId) {
    }

    public record DraftRequest(@NotBlank @Size(max = 60000) String body, UUID templateId,
                               @Size(max = 500) String changeNote) {
    }

    /** {@code version} and {@code pdfSha256}: the draft the party is reading (it must still be the one under review). */
    public record CodeRequest(@NotNull OtpChannel channel, @NotNull Integer version,
                              @NotBlank @Pattern(regexp = "[0-9a-fA-F]{64}") String pdfSha256) {
    }

    public record AcceptRequest(@NotBlank @Pattern(regexp = "\\d{6}") String code, @NotNull Integer version,
                                @NotBlank @Pattern(regexp = "[0-9a-fA-F]{64}") String pdfSha256) {
    }

    public record ChangeRequestRequest(@NotBlank @Size(max = 1000) String comment) {
    }

    public record ResolveChangeRequest(@Size(max = 500) String resolution) {
    }

    public record OfflinePaymentRequest(@NotBlank @Size(max = 120) String reference) {
    }

    public record InvoiceRequest(@NotBlank @Size(max = 60) String invoiceNumber) {
    }

    public record ScheduleRequest(@NotNull Instant scheduledAt, @Size(max = 300) String place) {
    }

    public record SignRequest(@NotBlank @Size(max = 30) String deedNumber, @Size(max = 120) String protocolRef,
                              @NotNull LocalDate signedOn) {
    }

    /** action: PRESENT, DEFECTIVE or REGISTER. */
    public record RegistryRequest(@NotNull @Pattern(regexp = "PRESENT|DEFECTIVE|REGISTER") String action,
                                  @Size(max = 40) String presentationNumber, @NotNull LocalDate date,
                                  @Size(max = 2000) String defects) {
    }

    // add-tramite-notarial-externo ---------------------------------------------------------------------------------

    /** A party as the notary declares it. The number is validated by type in the service. */
    public record ExternalPartyRequest(@NotBlank @Size(max = 160) String fullName,
                                       @NotBlank @Pattern(regexp = "NATIONAL_ID|RESIDENT_ID|PASSPORT") String idType,
                                       @NotBlank @Size(max = 30) String idNumber,
                                       @NotBlank @Email @Size(max = 254) String email,
                                       @Pattern(regexp = "\\+?[0-9][0-9 ()-]{6,18}[0-9]") String phone) {
    }

    /**
     * @param partiesAuthorized the notary declares that both parties authorised sharing these data with Motoria to
     *                          invite them (Ley 8968); must be true
     */
    public record ExternalCaseRequest(@NotBlank @Size(max = 20) String plate,
                                      @NotBlank @Size(max = 80) String brand,
                                      @NotBlank @Size(max = 80) String model,
                                      @NotNull @Min(1900) @Max(2100) Integer year,
                                      @NotNull @Positive @Digits(integer = 16, fraction = 2) BigDecimal declaredPrice,
                                      @NotBlank @Pattern(regexp = "CRC|USD") String currency,
                                      TransferCostPayer costPayer,
                                      @NotNull @Valid ExternalPartyRequest seller,
                                      @NotNull @Valid ExternalPartyRequest buyer,
                                      @NotNull Boolean partiesAuthorized) {
    }

    /** A new link for a party, optionally to a corrected e-mail or phone. */
    public record ResendInviteRequest(@Email @Size(max = 254) String email,
                                      @Pattern(regexp = "\\+?[0-9][0-9 ()-]{6,18}[0-9]") String phone) {
    }

    public record InviteTokenRequest(@NotBlank @Size(min = 20, max = 100) @Pattern(regexp = "[A-Za-z0-9_-]+") String token) {
    }

    /**
     * @param consent        true: the person consents to share their data with the notary of the file (Ley 8968)
     * @param consentVersion version of the consent text the person read
     */
    public record AcceptInviteRequest(@NotBlank @Size(min = 20, max = 100) @Pattern(regexp = "[A-Za-z0-9_-]+") String token,
                                      @NotNull Boolean consent, @NotBlank @Size(max = 20) String consentVersion) {
    }

    public record NotaryCancelRequest(@NotBlank @Size(max = 500) String reason) {
    }

    public record TemplateRequest(@NotBlank @Size(max = 120) String name, @Size(max = 500) String description,
                                  @NotBlank @Size(max = 60000) String body, Boolean active) {
    }

    public record CancelCaseRequest(@Size(max = 500) String reason) {
    }

    /** Backoffice: fees outside the range of the tariff; rejecting needs a reason (the fees go back to the tariff). */
    public record FeeReviewRequest(@NotNull Boolean approve, @Size(max = 500) String reason) {
    }

    /** Backoffice: notary fees held by a cancelled file go to the notary ({@code toNotary}) or back to the payer. */
    public record HeldFeesDecisionRequest(@NotNull Boolean toNotary, @NotBlank @Size(max = 500) String reason) {
    }
}
