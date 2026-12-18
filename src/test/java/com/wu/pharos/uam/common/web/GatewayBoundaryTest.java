package com.wu.pharos.uam.common.web;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.wu.pharos.uam.account.controller.AccountController;
import com.wu.pharos.uam.account.dto.AccountPage;
import com.wu.pharos.uam.account.dto.StatusRequest;
import com.wu.pharos.uam.account.dto.StatusResult;
import com.wu.pharos.uam.account.dto.TerminateRequest;
import com.wu.pharos.uam.account.dto.TerminateResult;
import com.wu.pharos.uam.account.service.AccountService;
import com.wu.pharos.uam.audit.controller.AuditController;
import com.wu.pharos.uam.audit.dto.AuditEventPage;
import com.wu.pharos.uam.audit.dto.AuditEventResponse;
import com.wu.pharos.uam.audit.service.AuditService;
import com.wu.pharos.uam.common.error.ApiExceptionHandler;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.springframework.http.MediaType;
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
      .perform(get("/v1/userProfile"))
      .andExpect(status().isOk())
      .andExpect(header().exists("X-Correlation-ID"))
      .andExpect(jsonPath("$.userProfiles").isEmpty());
    verify(accounts).list(0, 100, null);
  }

  @Test
  void applicationDoesNotAttemptToValidateGatewayHeaders() throws Exception {
    when(accounts.list(0, 100, null)).thenReturn(new AccountPage(List.of(), 0, 100, false));
    mvc
      .perform(get("/v1/userProfile").header("x-api-key", "not-validated-here").header("Authorization", "Bearer not-validated-here"))
      .andExpect(status().isOk())
      .andExpect(header().exists("X-Correlation-ID"));
    verify(accounts).list(0, 100, null);
  }

  @Test
  void gatewayOffloadDoesNotRemoveBusinessInputValidation() throws Exception {
    mvc
      .perform(get("/v1/userProfile").param("size", "0"))
      .andExpect(status().isBadRequest())
      .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    verifyNoInteractions(accounts, audit);
  }

  @Test
  void terminationOnUserProfileBindsTheEffectiveTimestamp() throws Exception {
    var terminatedAt = Instant.parse("2026-12-30T18:00:00Z");
    var request = new TerminateRequest(terminatedAt);
    when(accounts.terminate("WU100482", request))
      .thenReturn(new TerminateResult("WU100482", terminatedAt, terminatedAt.plusSeconds(3600), "SUCCESS"));

    mvc
      .perform(delete("/v1/userProfile/WU100482")
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
          {"terminatedAt":"2026-12-30T18:00:00Z"}
          """))
      .andExpect(status().isOk())
      .andExpect(jsonPath("$.terminatedAt").value("2026-12-30T18:00:00Z"));
    verify(accounts).terminate("WU100482", request);
  }

  @Test
  void readsAndReturnsUserProfileStatusOnTheStatusEndpoint() throws Exception {
    var request = new StatusRequest("DISABLED", null);
    var changedAt = Instant.parse("2026-12-18T15:00:00Z");
    when(accounts.status("WU100482", request)).thenReturn(new StatusResult("WU100482", "DISABLED", changedAt, "SUCCESS"));

    mvc
      .perform(put("/v1/userProfile/WU100482/status")
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
          {"userProfileStatus":"DISABLED","statusEffectiveAt":null}
          """))
      .andExpect(status().isOk())
      .andExpect(jsonPath("$.userProfileStatus").value("DISABLED"))
      .andExpect(jsonPath("$.accountStatus").doesNotExist());
    verify(accounts).status("WU100482", request);
  }

  @Test
  void internalAuditIsAvailableLocallyAndMustBeRestrictedAtTheGateway() throws Exception {
    var lifecycleId = UUID.fromString("b40f091e-8df9-4fa7-8a5e-d32845c17737");
    var event = new AuditEventResponse(UUID.randomUUID(), lifecycleId, "WU100482", "ACCOUNT_CREATED", null,
        Instant.parse("2026-12-18T15:00:00Z"), "unattributed", UUID.randomUUID(), null, null);
    when(audit.list(null, 0, 100)).thenReturn(new AuditEventPage(List.of(event), 0, 100, false));
    mvc
      .perform(get("/v1/audit-events"))
      .andExpect(status().isOk())
      .andExpect(jsonPath("$.auditEvents[0].userProfileLifecycleId").value(lifecycleId.toString()))
      .andExpect(jsonPath("$.auditEvents[0].accountLifecycleId").doesNotExist());
    verify(audit).list(null, 0, 100);
  }
}
