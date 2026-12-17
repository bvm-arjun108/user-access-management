package com.wu.pharos.uam.common.web;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.wu.pharos.uam.account.controller.AccountController;
import com.wu.pharos.uam.account.dto.AccountPage;
import com.wu.pharos.uam.account.service.AccountService;
import com.wu.pharos.uam.audit.controller.AuditController;
import com.wu.pharos.uam.audit.dto.AuditEventPage;
import com.wu.pharos.uam.audit.service.AuditService;
import com.wu.pharos.uam.common.error.ApiExceptionHandler;
import java.util.List;
import org.junit.jupiter.api.*;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class GatewayBoundaryTest {
  AccountService accounts;
  AuditService audit;
  MockMvc mvc;

  @BeforeEach
  void setup() {
    accounts = mock(AccountService.class);
    audit = mock(AuditService.class);
    mvc = MockMvcBuilders
      .standaloneSetup(new AccountController(accounts), new AuditController(audit))
      .setControllerAdvice(new ApiExceptionHandler())
      .addFilters(new CorrelationIdFilter())
      .build();
  }

  @Test
  void directLocalCallsNeedNoGatewayCredentials() throws Exception {
    when(accounts.list(0, 100, null)).thenReturn(new AccountPage(List.of(), 0, 100, false));
    mvc
      .perform(get("/api/v1/accounts"))
      .andExpect(status().isOk())
      .andExpect(header().exists("X-Correlation-ID"))
      .andExpect(jsonPath("$.accounts").isEmpty());
    verify(accounts).list(0, 100, null);
  }

  @Test
  void applicationDoesNotAttemptToValidateGatewayHeaders() throws Exception {
    when(accounts.list(0, 100, null)).thenReturn(new AccountPage(List.of(), 0, 100, false));
    mvc
      .perform(get("/api/v1/accounts").header("x-api-key", "not-validated-here").header("Authorization", "Bearer not-validated-here"))
      .andExpect(status().isOk())
      .andExpect(header().exists("X-Correlation-ID"));
    verify(accounts).list(0, 100, null);
  }

  @Test
  void gatewayOffloadDoesNotRemoveBusinessInputValidation() throws Exception {
    mvc
      .perform(get("/api/v1/accounts").param("size", "0"))
      .andExpect(status().isBadRequest())
      .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    verifyNoInteractions(accounts, audit);
  }

  @Test
  void internalAuditIsAvailableLocallyAndMustBeRestrictedAtTheGateway() throws Exception {
    when(audit.list(null, 0, 100)).thenReturn(new AuditEventPage(List.of(), 0, 100, false));
    mvc.perform(get("/api/v1/audit-events")).andExpect(status().isOk()).andExpect(jsonPath("$.auditEvents").isEmpty());
    verify(audit).list(null, 0, 100);
  }
}
