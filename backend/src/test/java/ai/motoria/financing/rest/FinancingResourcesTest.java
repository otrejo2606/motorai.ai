package ai.motoria.financing.rest;

import ai.motoria.common.dto.PageResponse;
import ai.motoria.financing.dto.FinancingViews;
import ai.motoria.financing.service.BankAgreementService;
import ai.motoria.financing.service.BankCatalogService;
import ai.motoria.financing.service.CreditLeadService;
import ai.motoria.financing.service.SettlementService;
import ai.motoria.financing.service.BuyerProfileService;
import ai.motoria.financing.service.CreditStudyService;
import io.quarkus.redis.datasource.RedisDataSource;
import io.quarkus.redis.datasource.keys.KeyCommands;
import io.quarkus.redis.datasource.value.ValueCommands;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-estudio-crediticio: who may call each endpoint and what the validation rejects. */
@QuarkusTest
class FinancingResourcesTest {

    @InjectMock
    BankCatalogService catalogService;

    @InjectMock
    BuyerProfileService profileService;

    @InjectMock
    CreditStudyService creditStudyService;

    @InjectMock
    CreditLeadService creditLeadService;

    @InjectMock
    BankAgreementService agreementService;

    @InjectMock
    SettlementService settlementService;

    @InjectMock
    RedisDataSource redisDataSource;

    @InjectMock
    JsonWebToken jwt;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        ValueCommands<String, Long> valueCommands = mock(ValueCommands.class);
        KeyCommands<String> keyCommands = mock(KeyCommands.class);
        when(redisDataSource.value(Long.class)).thenReturn(valueCommands);
        when(redisDataSource.key()).thenReturn(keyCommands);
        when(valueCommands.incr(anyString())).thenReturn(1L);
        when(jwt.getSubject()).thenReturn(null);
        when(catalogService.offeredProducts()).thenReturn(List.of());
        when(catalogService.list()).thenReturn(List.of());
        when(creditStudyService.oversight(any(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0));
        when(creditStudyService.bankApplications(any(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0));
        when(creditStudyService.myApplications()).thenReturn(List.of());
    }

    @Test
    void productsAndSimulationArePublic() {
        given().when().get("/financing/products").then().statusCode(200);
        given().contentType("application/json")
                .body("{\"listingId\":\"" + UUID.randomUUID() + "\",\"downPayment\":1000,\"termMonths\":60}")
                .when().post("/financing/simulations").then().statusCode(204);
        verify(creditStudyService).simulate(any());
    }

    @Test
    void simulationRejectsImpossibleTerms() {
        given().contentType("application/json")
                .body("{\"listingId\":\"" + UUID.randomUUID() + "\",\"downPayment\":-1,\"termMonths\":200}")
                .when().post("/financing/simulations").then().statusCode(400);
    }

    @Test
    void theProfileAndRequestsNeedASession() {
        given().when().get("/me/financial-profile").then().statusCode(401);
        given().when().get("/me/credit-applications").then().statusCode(401);
        given().when().get("/bank/credit-applications").then().statusCode(401);
        given().when().get("/admin/financing/banks").then().statusCode(401);
    }

    @Test
    @TestSecurity(user = "buyer", roles = "BUYER")
    void aBuyerKeepsTheirProfileButCannotSeeBanksWork() {
        given().contentType("application/json").body("""
                {"currency":"CRC","netMonthlyIncome":1200000,"monthlyExpenses":450000,
                 "monthlyDebtPayments":80000,"employmentType":"SALARIED","employmentMonths":36}""")
                .when().put("/me/financial-profile").then().statusCode(204);
        verify(profileService).save(any());
        given().contentType("application/json").body("""
                {"currency":"CRC","netMonthlyIncome":0,"monthlyExpenses":450000,
                 "employmentType":"SALARIED","employmentMonths":36}""")
                .when().put("/me/financial-profile").then().statusCode(400);
        given().when().delete("/me/financial-profile").then().statusCode(204);
        given().when().get("/me/credit-applications").then().statusCode(200);
        UUID id = UUID.randomUUID();
        given().when().post("/me/credit-applications/" + id + "/withdraw").then().statusCode(204);
        verify(creditStudyService).withdraw(id);

        given().when().get("/bank/credit-applications").then().statusCode(403);
        given().when().get("/admin/financing/banks").then().statusCode(403);
    }

    @Test
    @TestSecurity(user = "bank", roles = "BANK")
    void aBankAnswersRequests() {
        given().when().get("/bank/credit-applications?status=SENT").then().statusCode(200);
        UUID id = UUID.randomUUID();
        given().contentType("application/json").body("{\"decision\":\"PREAPPROVED\",\"offeredRate\":9.5}")
                .when().post("/bank/credit-applications/" + id + "/decision").then().statusCode(204);
        verify(creditStudyService).decide(eq(id), any(FinancingViews.DecisionRequest.class));
        // B9: reading a request has no side effects; opening it for review is an explicit POST.
        given().when().get("/bank/credit-applications/" + id).then().statusCode(204);
        verify(creditStudyService).bankApplication(id);
        verify(creditStudyService, org.mockito.Mockito.never()).startBankReview(any());
        given().when().post("/bank/credit-applications/" + id + "/review").then().statusCode(204);
        verify(creditStudyService).startBankReview(id);
        given().contentType("application/json").body("{\"name\":\"X\"}")
                .when().post("/admin/financing/banks").then().statusCode(403);
    }

    @Test
    @TestSecurity(user = "backoffice", roles = "BACKOFFICE")
    void theBackofficeFollowsButDoesNotEditBanks() {
        given().when().get("/admin/financing/banks").then().statusCode(200);
        given().when().get("/admin/financing/credit-applications").then().statusCode(200);
        verify(creditStudyService).oversight(isNull(), eq(0), eq(20));
        given().contentType("application/json").body("{\"name\":\"Banco\"}")
                .when().post("/admin/financing/banks").then().statusCode(403);
    }

    @Test
    @TestSecurity(user = "admin", roles = "ADMIN")
    void anAdminLoadsBanksAndConditions() {
        given().contentType("application/json").body("{\"name\":\"Banco Aurora\",\"website\":\"http://x\"}")
                .when().post("/admin/financing/banks").then().statusCode(400);
        given().contentType("application/json").body("{\"name\":\"Banco Aurora\",\"website\":\"https://aurora.example\"}")
                .when().post("/admin/financing/banks").then().statusCode(204);
        UUID bank = UUID.randomUUID();
        String product = """
                {"name":"Prendario","currency":"CRC","annualRate":9.95,"rateType":"VARIABLE","minDownPaymentPct":20,
                 "minTermMonths":12,"maxTermMonths":96,"maxDebtRatioPct":40,"originationFeePct":1.5}""";
        given().contentType("application/json").body(product)
                .when().post("/admin/financing/banks/" + bank + "/products").then().statusCode(204);
        given().contentType("application/json").body(product.replace("\"maxTermMonths\":96", "\"maxTermMonths\":6"))
                .when().post("/admin/financing/banks/" + bank + "/products").then().statusCode(400);
        given().contentType("application/json").body(product.replace("\"currency\":\"CRC\"", "\"currency\":\"EUR\""))
                .when().post("/admin/financing/banks/" + bank + "/products").then().statusCode(400);
    }

    @Test
    @TestSecurity(user = "bank", roles = "BANK")
    void aBankAcceptsFormalizesAndSeesItsSettlements() {
        UUID id = UUID.randomUUID();
        given().contentType("application/json").body("{\"decision\":\"ACCEPTED\"}")
                .when().post("/bank/credit-applications/" + id + "/lead").then().statusCode(204);
        verify(creditLeadService).decideLead(eq(id), any());
        given().contentType("application/json").body("{\"decision\":\"REJECTED\"}")
                .when().post("/bank/credit-applications/" + id + "/lead").then().statusCode(400);
        given().contentType("application/json").body("{\"decision\":\"PENDING\",\"note\":\"x\"}")
                .when().post("/bank/credit-applications/" + id + "/lead").then().statusCode(400);
        given().contentType("application/json").body("{\"note\":\"Ya era cliente\",\"evidenceUrl\":\"crm 12\"}")
                .when().post("/bank/credit-applications/" + id + "/prior-contact").then().statusCode(400);
        given().contentType("application/json")
                .body("{\"note\":\"Ya era cliente\",\"evidenceUrl\":\"https://banco.demo/crm/12\"}")
                .when().post("/bank/credit-applications/" + id + "/prior-contact").then().statusCode(204);
        given().contentType("application/json").body("{\"disbursedAmount\":15000}")
                .when().post("/bank/credit-applications/" + id + "/formalization").then().statusCode(400);
        given().contentType("application/json")
                .body("{\"disbursedAmount\":15000,\"formalizedOn\":\"2026-12-01\",\"includesInsurance\":true}")
                .when().post("/bank/credit-applications/" + id + "/formalization").then().statusCode(204);
        verify(creditLeadService).formalize(eq(id), any());
        given().contentType("application/json").body("{\"note\":\"Desistió\"}")
                .when().post("/bank/credit-applications/" + id + "/cancellation").then().statusCode(204);
        given().when().get("/bank/settlements").then().statusCode(200);
        given().when().get("/bank/agreement").then().statusCode(204);
        when(settlementService.myCsv(id)).thenReturn("codigo_mot\n");
        given().when().get("/bank/settlements/" + id + "/csv").then().statusCode(200)
                .contentType(org.hamcrest.Matchers.containsString("text/csv"));
        given().when().get("/admin/financing/settlements").then().statusCode(403);
    }

    @Test
    @TestSecurity(user = "buyer", roles = "BUYER")
    void aBuyerSeesNoRemuneration() {
        given().when().get("/bank/settlements").then().statusCode(403);
        given().when().get("/bank/agreement").then().statusCode(403);
        given().when().get("/admin/financing/settlements").then().statusCode(403);
        given().when().get("/admin/financing/banks/" + UUID.randomUUID() + "/agreement").then().statusCode(403);
    }

    @Test
    @TestSecurity(user = "admin", roles = "ADMIN")
    void theAdminReconcilesTheBankPayment() {
        UUID id = UUID.randomUUID();
        given().contentType("application/json").body("{\"note\":\"Confirmada\"}")
                .when().post("/admin/financing/settlements/" + id + "/reconcile").then().statusCode(204);
        verify(settlementService).reconcile(id, "Confirmada");
    }

    @Test
    @TestSecurity(user = "backoffice", roles = "BACKOFFICE")
    void theBackofficeWorksTheSettlementsButDoesNotSignAgreements() {
        given().when().get("/admin/financing/settlements?period=2026-11").then().statusCode(200);
        verify(settlementService).list(eq("2026-11"), isNull());
        UUID id = UUID.randomUUID();
        // B2: reconciling the bank's payment is ADMIN only.
        given().contentType("application/json").body("{\"note\":\"Confirmada\"}")
                .when().post("/admin/financing/settlements/" + id + "/reconcile").then().statusCode(403);
        verify(settlementService, org.mockito.Mockito.never()).reconcile(any(), any());
        when(settlementService.csv(id)).thenReturn("codigo_mot\n");
        given().when().get("/admin/financing/settlements/" + id + "/csv").then().statusCode(200);
        given().contentType("application/json").body("{\"period\":\"2026-11\"}")
                .when().post("/admin/financing/settlements/generate").then().statusCode(403);
        given().contentType("application/json").body(AGREEMENT)
                .when().put("/admin/financing/banks/" + id + "/agreement").then().statusCode(403);
        given().when().get("/admin/financing/agreement-defaults").then().statusCode(204);
    }

    private static final String AGREEMENT = """
            {"mode":"PER_DISBURSEMENT","requestFee":25,"disbursementPct":0.85,"leasingPct":1,"minFee":100,
             "maxFee":500,"attributionDays":30,"priorContactDays":7,"validFrom":"2026-01-01"}""";

    @Test
    @TestSecurity(user = "admin", roles = "ADMIN")
    void anAdminSignsTheAgreementAndSettlesAClosedMonth() {
        UUID bankId = UUID.randomUUID();
        given().contentType("application/json").body(AGREEMENT)
                .when().put("/admin/financing/banks/" + bankId + "/agreement").then().statusCode(204);
        verify(agreementService).save(eq(bankId), any());
        given().contentType("application/json").body(AGREEMENT.replace("\"leasingPct\":1", "\"leasingPct\":0.5"))
                .when().put("/admin/financing/banks/" + bankId + "/agreement").then().statusCode(400);
        given().contentType("application/json").body(AGREEMENT.replace("\"maxFee\":500", "\"maxFee\":50"))
                .when().put("/admin/financing/banks/" + bankId + "/agreement").then().statusCode(400);
        given().contentType("application/json").body(AGREEMENT.replace("\"mode\":\"PER_DISBURSEMENT\",", ""))
                .when().put("/admin/financing/banks/" + bankId + "/agreement").then().statusCode(400);
        given().contentType("application/json").body("{\"period\":\"2026-13\"}")
                .when().post("/admin/financing/settlements/generate").then().statusCode(400);
        given().contentType("application/json").body("{\"period\":\"2026-11\"}")
                .when().post("/admin/financing/settlements/generate").then().statusCode(200);
        verify(settlementService).generateNow("2026-11");
    }
}
