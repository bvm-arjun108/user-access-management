package com.wu.pharos.uam;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.wu.pharos.uam.account.dto.*;
import com.wu.pharos.uam.account.service.AccountMapper;
import com.wu.pharos.uam.audit.service.AuditService;
import com.wu.pharos.uam.common.web.CorrelationIdFilter;
import com.wu.pharos.uam.persistence.entity.*;
import com.wu.pharos.uam.persistence.repository.AuditRepository;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.data.domain.*;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class AuditServiceTest {
  @Mock
  AuditRepository repository;
  final JsonMapper json = JsonMapper.builder().findAndAddModules().build();
  AuditService service;

  @BeforeEach
  void setup() {
    service = new AuditService(repository, json);
    MDC.put(CorrelationIdFilter.MDC_KEY, "b40f091e-8df9-4fa7-8a5e-d32845c17737");
    MDC.put(CorrelationIdFilter.CALLER_KEY, "ipass-service");
  }

  @AfterEach
  void cleanup() {
    MDC.clear();
  }

  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  void recordsHistoricalSnapshotWithOrWithoutCallerContext(boolean callerKnown) throws Exception {
    if (!callerKnown) {
      MDC.remove(CorrelationIdFilter.CALLER_KEY);
    }
    var request = json.readValue(getClass().getResourceAsStream("/create-account.json"), CreateAccountRequest.class);
    var employee = new EmployeeEntity();
    var mapper = new AccountMapper();
    mapper.apply(employee, request);
    employee.setEmployeeId(request.employeeId());
    employee.setOktaAccountId(request.oktaAccountId());
    employee.setAccountLifecycleId(UUID.randomUUID());
    employee.setAccountStatus("DISABLED");
    employee.setStatusChangedAt(Instant.parse("2026-12-16T12:00:00Z"));
    var before = mapper.account(employee, List.of());
    service.record(employee, "ACCOUNT_TERMINATED", null, employee.getStatusChangedAt(), before, null);
    var captured = ArgumentCaptor.forClass(AuditEventEntity.class);
    verify(repository).saveAndFlush(captured.capture());
    employee.setCity("Changed after audit");
    var saved = captured.getValue();
    assertThat(saved.getEventId()).isNotNull();
    assertThat(saved.getAccountLifecycleId()).isEqualTo(employee.getAccountLifecycleId());
    assertThat(saved.getPerformedBy()).isEqualTo(callerKnown ? "ipass-service" : "unattributed");
    assertThat(saved.getEffectiveAt()).isNull();
    assertThat(saved.getAfterSnapshot()).isNull();
    assertThat(json.readTree(saved.getBeforeSnapshot()).get("userProfileStatus").asString()).isEqualTo("DISABLED");
    assertThat(json.readTree(saved.getBeforeSnapshot()).get("city").asString()).isEqualTo(request.city());
    assertThat(saved.getCorrelationId().toString()).isEqualTo(MDC.get(CorrelationIdFilter.MDC_KEY));
  }

  @Test
  void historyIsReadableWithoutAnyCurrentAccountAndKeepsRehireLifecyclesSeparate() {
    var older = new AuditEventEntity();
    older.setEventId(UUID.randomUUID());
    older.setAccountLifecycleId(UUID.randomUUID());
    older.setEmployeeId("WU100482");
    older.setAction("ACCOUNT_TERMINATED");
    older.setProcessedAt(Instant.parse("2026-12-15T12:00:00Z"));
    older.setBeforeSnapshot("{\"employeeId\":\"WU100482\",\"accountStatus\":\"DISABLED\"}");
    var newer = new AuditEventEntity();
    newer.setEventId(UUID.randomUUID());
    newer.setAccountLifecycleId(UUID.randomUUID());
    newer.setEmployeeId("WU100482");
    newer.setAction("ACCOUNT_CREATED");
    newer.setProcessedAt(Instant.parse("2026-12-16T12:00:00Z"));
    newer.setAfterSnapshot("{\"employeeId\":\"WU100482\"}");
    when(repository.findByEmployeeId(eq("WU100482"), any(Pageable.class))).thenReturn(new SliceImpl<>(List.of(newer, older)));
    var page = service.list("WU100482", 0, 100);
    assertThat(page.auditEvents()).hasSize(2);
    assertThat(page.auditEvents().get(0).userProfileLifecycleId()).isEqualTo(newer.getAccountLifecycleId());
    assertThat(page.auditEvents().get(1).userProfileLifecycleId()).isEqualTo(older.getAccountLifecycleId());
    assertThat(page.auditEvents().get(0).before()).isNull();
    assertThat(page.auditEvents().get(1).after()).isNull();
    assertThat(page.auditEvents().get(1).before().get("userProfileStatus").asString()).isEqualTo("DISABLED");
    assertThat(page.auditEvents().get(1).before().has("accountStatus")).isFalse();
    assertThat(older.getBeforeSnapshot()).contains("accountStatus");
  }

  @Test
  void unknownEmployeeReturnsEmptyHistory() {
    when(repository.findByEmployeeId(eq("UNKNOWN"), any(Pageable.class))).thenReturn(new SliceImpl<>(List.of()));
    assertThat(service.list("UNKNOWN", 0, 100).auditEvents()).isEmpty();
  }
}
