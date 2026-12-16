package com.wu.pharos.uam.account.controller;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.wu.pharos.uam.account.dto.AccountPage;
import com.wu.pharos.uam.account.service.AccountService;
import com.wu.pharos.uam.common.error.ApiExceptionHandler;
import com.wu.pharos.uam.common.web.CorrelationIdFilter;
import java.util.List;
import org.junit.jupiter.api.*;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class AccountRoleFilterTest {
  AccountService service;
  MockMvc mvc;

  @BeforeEach
  void setup() {
    service = mock(AccountService.class);
    mvc = MockMvcBuilders
      .standaloneSetup(new AccountController(service))
      .setControllerAdvice(new ApiExceptionHandler())
      .addFilters(new CorrelationIdFilter())
      .build();
  }

  @Test
  void omittedFilterKeepsTheExistingAccountList() throws Exception {
    when(service.list(0, 100, null)).thenReturn(new AccountPage(List.of(), 0, 100, false));
    mvc.perform(get("/api/v1/accounts")).andExpect(status().isOk()).andExpect(jsonPath("$.accounts").isEmpty());
    verify(service).list(0, 100, null);
  }

  @Test
  void exactDisplayNameAndPaginationReachTheServiceUnchanged() throws Exception {
    when(service.list(2, 10, "Pharos KYC Analyst QA")).thenReturn(new AccountPage(List.of(), 2, 10, false));
    mvc
      .perform(get("/api/v1/accounts").param("roleDisplayName", "Pharos KYC Analyst QA").param("page", "2").param("size", "10"))
      .andExpect(status().isOk())
      .andExpect(jsonPath("$.page").value(2))
      .andExpect(jsonPath("$.size").value(10));
    verify(service).list(2, 10, "Pharos KYC Analyst QA");
  }

  @Test
  void blankOrOversizedFilterReturns400InsteadOfAllAccounts() throws Exception {
    for (String value : List.of("", "   ", "x".repeat(201))) {
      mvc
        .perform(get("/api/v1/accounts").param("roleDisplayName", value))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }
    verifyNoInteractions(service);
  }

  @Test
  void filterDoesNotBypassPaginationValidation() throws Exception {
    mvc.perform(get("/api/v1/accounts").param("roleDisplayName", "KYC_ANALYST_QA").param("size", "501")).andExpect(status().isBadRequest());
    verifyNoInteractions(service);
  }
}
