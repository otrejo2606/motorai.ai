package ai.motoria.financing.service;

import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.financing.domain.Bank;
import ai.motoria.financing.exception.FinancingErrorCodes;
import ai.motoria.financing.repository.BankOperatorRepository;
import ai.motoria.financing.repository.BankRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** B9: the operators of a deactivated bank lose the bank portal. Fictitious data. */
class BankOperatorAccessTest {

    private final UUID operatorId = UUID.randomUUID();
    private BankCatalogService service;
    private Bank bank;

    @BeforeEach
    void setUp() {
        service = new BankCatalogService();
        service.currentUser = mock(CurrentUser.class);
        service.bankRepository = mock(BankRepository.class);
        service.operatorRepository = mock(BankOperatorRepository.class);
        bank = Bank.register("Banco Ficticio", "credito@banco.test", null);
        when(service.currentUser.id()).thenReturn(operatorId);
        when(service.operatorRepository.bankOf(operatorId)).thenReturn(Optional.of(bank.getId()));
        when(service.bankRepository.findByIdOptional(bank.getId())).thenReturn(Optional.of(bank));
    }

    @Test
    void theOperatorOfAnActiveBankWorks() {
        assertEquals(bank.getId(), service.myBankId());
    }

    @Test
    void theOperatorOfADeactivatedBankIsRefused() {
        bank.update("Banco Ficticio", "credito@banco.test", null, false);

        ForbiddenOperationException refused = assertThrows(ForbiddenOperationException.class, service::myBankId);
        assertEquals(FinancingErrorCodes.BANK_INACTIVE, refused.getCode());
    }
}
