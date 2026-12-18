package com.wu.pharos.uam.account.controller;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.wu.pharos.uam.account.dto.RemoveRoleRequest;
import com.wu.pharos.uam.account.dto.RoleResult;
import com.wu.pharos.uam.account.dto.RoleRequest;
import com.wu.pharos.uam.account.service.AccountService;
import com.wu.pharos.uam.common.error.ApiExceptionHandler;
import com.wu.pharos.uam.common.web.CorrelationIdFilter;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class AccountRoleBatchTest {
  private static final String PATH = "/v1/userProfile/WU100482/roles";
  private static final String ROLE =
      """
      {
        "entitlementValue": "00gbk47m98621pqrs",
        "entitlementType": "roles",
        "displayName": "BKYC_ANALYST_QA",
        "roleDescription": "BKYC Analyst access in Pharos QA",
        "isPharosGroup": true,
        "isAvailableForRequest": true,
        "isPrivileged": false,
        "assignedAt": null
      }
      """;
  private final AccountService service = mock(AccountService.class);
  private final org.springframework.test.web.servlet.MockMvc mvc = MockMvcBuilders
    .standaloneSetup(new AccountController(service))
    .setControllerAdvice(new ApiExceptionHandler())
    .addFilters(new CorrelationIdFilter())
    .build();

  @Test
  void acceptsTopLevelRoleArray() throws Exception {
    when(service.addRoles(eq("WU100482"), anyList())).thenAnswer(call -> {
      List<RoleRequest> roles = call.getArgument(1);
      return new RoleResult("WU100482", roles.stream().map(RoleRequest::entitlementValue).toList(), "SUCCESS");
    });
    String second = ROLE.replace("00gbk47m98621pqrs", "00ggs68n75432uvwx").replace("BKYC", "GSI");
    mvc
      .perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content("[" + ROLE + "," + second + "]"))
      .andExpect(status().isOk())
      .andExpect(jsonPath("$.entitlementValues[0]").value("00gbk47m98621pqrs"))
      .andExpect(jsonPath("$.entitlementValues[1]").value("00ggs68n75432uvwx"));
  }

  @Test
  void rejectsInvalidArraysWithoutCallingService() throws Exception {
    String invalidRole = ROLE.replace("BKYC_ANALYST_QA", "");
    for (String body : List.of("[]", "[null]", ROLE, "[" + ROLE + "," + invalidRole + "]")) {
      mvc
        .perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }
    verifyNoInteractions(service);
  }

  @Test
  void removesMultipleRolesWithOneRequest() throws Exception {
    var ids = List.of("00gbk47m98621pqrs", "00ggs68n75432uvwx");
    var request = new RemoveRoleRequest(ids, null);
    when(service.removeRoles("WU100482", request)).thenReturn(new RoleResult("WU100482", ids, "SUCCESS"));

    mvc
      .perform(delete(PATH)
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
        {"entitlementValues":["00gbk47m98621pqrs","00ggs68n75432uvwx"],"removedAt":null}
        """))
      .andExpect(status().isOk())
      .andExpect(jsonPath("$.entitlementValues[0]").value(ids.get(0)))
      .andExpect(jsonPath("$.entitlementValues[1]").value(ids.get(1)));
    verify(service).removeRoles("WU100482", request);
  }

  @Test
  void rejectsInvalidRemovalBatchesBeforeCallingService() throws Exception {
    for (String body :
        List.of("{\"removedAt\":null}", "{\"entitlementValues\":[],\"removedAt\":null}",
            "{\"entitlementValues\":[\"00gbk47m98621pqrs\",\"GSI_ANALYST_QA\"],\"removedAt\":null}",
            "{\"entitlementValues\":[\"00gbk47m98621pqrs\",null],\"removedAt\":null}",
            "{\\\"entitlementValues\\\":" + "[\\\"00gbk47m98621pqrs\\\"]}")) {
      mvc
        .perform(delete(PATH).contentType(MediaType.APPLICATION_JSON).content(body))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }
    verifyNoInteractions(service);
  }
}
