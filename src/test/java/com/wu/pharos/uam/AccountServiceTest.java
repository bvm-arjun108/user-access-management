package com.wu.pharos.uam;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.wu.pharos.uam.account.dto.*;
import com.wu.pharos.uam.account.service.*;
import com.wu.pharos.uam.audit.service.AuditService;
import com.wu.pharos.uam.common.error.ApiException;
import com.wu.pharos.uam.persistence.entity.*;
import com.wu.pharos.uam.persistence.repository.*;
import jakarta.persistence.EntityManager;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {
  static final Instant NOW = Instant.parse("2026-12-16T12:00:00Z");
  static final UUID LIFECYCLE = UUID.fromString("83a40a13-d354-492e-9d85-cf47c3698e81");
  @Mock
  EmployeeRepository employees;
  @Mock
  RoleRepository roles;
  @Mock
  AssignmentRepository assignments;
  @Mock
  AuditRepository auditRepository;
  @Mock
  AuditService audit;
  @Mock
  TransactionLocks locks;
  @Mock
  EntityManager entityManager;
  final AccountMapper mapper = new AccountMapper();
  final JsonMapper json = JsonMapper.builder().findAndAddModules().build();
  AccountService service;
  CreateAccountRequest initial;
  EmployeeEntity employee;

  @BeforeEach
  void setup() throws Exception {
    initial = json.readValue(getClass().getResourceAsStream("/create-account.json"), CreateAccountRequest.class);
    employee = new EmployeeEntity();
    mapper.apply(employee, initial);
    employee.setEmployeeId(initial.employeeId());
    employee.setOktaAccountId(initial.oktaAccountId());
    employee.setAccountLifecycleId(LIFECYCLE);
    employee.setAccountStatus("ENABLED");
    employee.setStatusChangedAt(NOW.minusSeconds(86400));
    service = new AccountService(employees, roles, assignments, auditRepository, audit, mapper, locks, entityManager,
        Clock.fixed(NOW, ZoneOffset.UTC));
  }

  RoleEntity definition(RoleRequest request) {
    RoleEntity r = new RoleEntity();
    mapper.apply(r, request);
    return r;
  }

  RoleAssignmentEntity kyc() {
    return new RoleAssignmentEntity(employee, definition(initial.iPassRoles().get(0)), initial.iPassRoles().get(0).assignedAt());
  }

  RoleRequest secondRole() {
    RoleRequest r = initial.iPassRoles().get(0);
    return new RoleRequest("00gbk47m98621pqrs", r.entitlementType(), "BKYC_ANALYST_QA", "BKYC Analyst access", true, true, false, NOW);
  }

  void existing() {
    when(employees.findById(initial.employeeId())).thenReturn(Optional.of(employee));
  }

  void snapshots(List<RoleAssignmentEntity> current) {
    when(assignments.findForAccounts(anyCollection())).thenAnswer(i -> List.copyOf(current));
  }

  void persistAssignments(List<RoleAssignmentEntity> current) {
    doAnswer(i -> {
      if (i.getArgument(0) instanceof RoleAssignmentEntity a) {
        current.add(a);
      }
      return null;
    }).when(entityManager).persist(any());
  }

  UpdateAccountRequest profile(String city) {
    ObjectNode node = (ObjectNode) json.valueToTree(initial);
    node.remove(List.of("employeeId", "oktaAccountId", "iPassRoles"));
    node.put("city", city);
    return json.treeToValue(node, UpdateAccountRequest.class);
  }

  CreateAccountRequest contractor(String supplier) {
    ObjectNode node = (ObjectNode) json.valueToTree(initial);
    node.put("sourceSystem", "VNDLY").put("employeeClass", "Contractor");
    if (supplier == null) {
      node.putNull("supplier");
    } else {
      node.put("supplier", supplier);
    }
    return json.treeToValue(node, CreateAccountRequest.class);
  }

  @Test
  void readsCompleteAccountWithRoleMetadata() {
    existing();
    snapshots(List.of(kyc()));
    var account = service.get(initial.employeeId());
    assertThat(account.employeeId()).isEqualTo(initial.employeeId());
    assertThat(account.oktaAccountId()).isEqualTo(initial.oktaAccountId());
    assertThat(account.manager()).isEqualTo(initial.manager());
    assertThat(account.jobDetails()).isEqualTo(initial.jobDetails());
    assertThat(account.iPassRoles()).hasSize(1);
    assertThat(account.iPassRoles().get(0).displayName()).isEqualTo(initial.iPassRoles().get(0).displayName());
    verifyNoInteractions(audit);
  }

  @Test
  void listsAccountsWithFullRolesAndPagination() {
    when(employees.findAllBy(any(Pageable.class))).thenReturn(new SliceImpl<>(List.of(employee), PageRequest.of(0, 1), true));
    snapshots(List.of(kyc()));
    var page = service.list(0, 1, null);
    assertThat(page.userProfiles()).hasSize(1);
    assertThat(page.userProfiles().get(0).iPassRoles()).hasSize(1);
    assertThat(page.hasNext()).isTrue();
    verify(employees)
      .findAllBy(PageRequest.of(0, 1,
          Sort.by(Sort.Order.asc("firstName").ignoreCase(), Sort.Order.asc("lastName").ignoreCase(), Sort.Order.asc("employeeId"))));
  }

  @Test
  void emptyAccountPageDoesNotQueryAssignments() {
    when(employees.findAllBy(any(Pageable.class))).thenReturn(new SliceImpl<>(List.of()));
    assertThat(service.list(0, 100, null).userProfiles()).isEmpty();
    verifyNoInteractions(assignments);
  }

  @Test
  void roleDisplayNameFilterKeepsCompleteProfileOtherRolesAndDisabledAccounts() {
    employee.setAccountStatus("DISABLED");
    String displayName = initial.iPassRoles().get(0).displayName();
    when(employees.findByRoleDisplayName(eq(displayName), any(Pageable.class)))
      .thenReturn(new SliceImpl<>(List.of(employee), PageRequest.of(1, 1), true));
    snapshots(List.of(kyc(), new RoleAssignmentEntity(employee, definition(secondRole()), NOW)));
    var result = service.list(1, 1, displayName);
    assertThat(result.userProfiles()).hasSize(1);
    var account = result.userProfiles().getFirst();
    assertThat(account.userProfileStatus()).isEqualTo("DISABLED");
    assertThat(account.manager()).isEqualTo(initial.manager());
    assertThat(account.iPassRoles()).extracting(AssignedRoleResponse::displayName).containsExactly(displayName, "BKYC_ANALYST_QA");
    assertThat(result.page()).isEqualTo(1);
    assertThat(result.size()).isEqualTo(1);
    assertThat(result.hasNext()).isTrue();
    var pageable = ArgumentCaptor.forClass(Pageable.class);
    verify(employees).findByRoleDisplayName(eq(displayName), pageable.capture());
    assertThat(pageable.getValue().getSort())
      .isEqualTo(Sort.by(Sort.Order.asc("firstName").ignoreCase(), Sort.Order.asc("lastName").ignoreCase(), Sort.Order.asc("employeeId")));
    verify(employees, never()).findAllBy(any(Pageable.class));
    verifyNoInteractions(roles, audit);
  }

  @Test
  void unmatchedRoleDisplayNameReturnsEmptyAccountsWithoutCatalogLookup() {
    when(employees.findByRoleDisplayName(eq("NO_MATCH"), any(Pageable.class))).thenReturn(new SliceImpl<>(List.of()));
    var result = service.list(0, 100, "NO_MATCH");
    assertThat(result.userProfiles()).isEmpty();
    assertThat(result.hasNext()).isFalse();
    verifyNoInteractions(assignments, roles, audit);
  }

  @Test
  void roleCatalogIncludesKnownNonRequestableRoles() {
    var role = definition(initial.iPassRoles().get(0));
    role.setIsAvailableForRequest(false);
    when(roles.findAllBy(any(Pageable.class))).thenReturn(new SliceImpl<>(List.of(role)));
    var page = service.listRoles(0, 100);
    assertThat(page.roles()).hasSize(1);
    assertThat(page.roles().get(0).isAvailableForRequest()).isFalse();
    assertThat(page.roles().get(0).roleDescription()).isEqualTo(role.getRoleDescription());
  }

  @Test
  void creationEnablesAccountAndAssignsOnlySuppliedRoles() {
    List<RoleAssignmentEntity> current = new ArrayList<>();
    snapshots(current);
    persistAssignments(current);
    var result = service.create(initial);
    assertThat(result.status()).isEqualTo("SUCCESS");
    assertThat(current).hasSize(1);
    var created = current.get(0).getEmployee();
    assertThat(created.getAccountStatus()).isEqualTo("ENABLED");
    assertThat(created.getAccountLifecycleId()).isNotNull().isNotEqualTo(LIFECYCLE);
    assertThat(created.getStatusChangedAt()).isEqualTo(NOW);
    assertThat(current.get(0).getAssignedAt()).isEqualTo(initial.iPassRoles().get(0).assignedAt());
    var after = ArgumentCaptor.forClass(AccountResponse.class);
    verify(audit).record(eq(created), eq("ACCOUNT_CREATED"), eq(initial.employeeUpdatedAt()), eq(NOW), isNull(), after.capture());
    assertThat(after.getValue().iPassRoles()).hasSize(1);
    verifyNoInteractions(auditRepository);
  }

  @Test
  void duplicateEntitlementValuesAreRejectedBeforeAnyWrite() {
    ObjectNode node = (ObjectNode) json.valueToTree(initial);
    ((tools.jackson.databind.node.ArrayNode) node.get("iPassRoles")).add(node.get("iPassRoles").get(0));
    var duplicate = json.treeToValue(node, CreateAccountRequest.class);
    assertThatThrownBy(() -> service.create(duplicate)).isInstanceOf(ApiException.class).hasMessageContaining("only once");
    verifyNoInteractions(entityManager, audit);
  }

  @Test
  void existingAccountCannotBeCreatedAgain() {
    when(employees.existsById(initial.employeeId())).thenReturn(true);
    assertThatThrownBy(() -> service.create(initial)).isInstanceOf(ApiException.class).hasMessageContaining("already exists");
    verifyNoInteractions(entityManager, audit);
  }

  @Test
  void conflictingOktaIdentityIsRejected() {
    when(employees.existsByOktaAccountId(initial.oktaAccountId())).thenReturn(true);
    assertThatThrownBy(() -> service.create(initial)).isInstanceOf(ApiException.class).hasMessageContaining("another employee");
    verifyNoInteractions(entityManager, audit);
  }

  @Test
  void vndlyContractorNeedsNonblankSupplier() {
    for (String supplier : Arrays.asList(null, "", "   ")) {
      assertThatThrownBy(() -> service.create(contractor(supplier))).isInstanceOf(ApiException.class).hasMessageContaining("supplier");
    }
    verifyNoInteractions(entityManager, audit);
  }

  @Test
  void profileReplacementPreservesIdentityStatusAndRoles() {
    existing();
    employee.setAccountStatus("DISABLED");
    snapshots(List.of(kyc()));
    service.update(initial.employeeId(), profile("New York"));
    assertThat(employee.getCity()).isEqualTo("New York");
    assertThat(employee.getOktaAccountId()).isEqualTo(initial.oktaAccountId());
    assertThat(employee.getAccountStatus()).isEqualTo("DISABLED");
    var before = ArgumentCaptor.forClass(AccountResponse.class);
    var after = ArgumentCaptor.forClass(AccountResponse.class);
    verify(audit).record(eq(employee), eq("PROFILE_UPDATED"), eq(initial.employeeUpdatedAt()), eq(NOW), before.capture(), after.capture());
    assertThat(before.getValue().city()).isEqualTo("Denver");
    assertThat(after.getValue().city()).isEqualTo("New York");
    assertThat(after.getValue().iPassRoles()).isEqualTo(before.getValue().iPassRoles());
  }

  @Test
  void unchangedProfileDoesNotCreateAnotherAuditEvent() {
    existing();
    snapshots(List.of(kyc()));
    service.update(initial.employeeId(), profile(initial.city()));
    verifyNoInteractions(audit);
  }

  @Test
  void roleBatchKeepsExistingRolesAndAuditsEachAddition() {
    existing();
    employee.setAccountStatus("DISABLED");
    List<RoleAssignmentEntity> current = new ArrayList<>(List.of(kyc()));
    snapshots(current);
    persistAssignments(current);
    var bkyc = secondRole();
    var gsi = new RoleRequest("00ggs68n75432uvwx", "roles", "GSI_ANALYST_QA", "GSI Analyst access", true, true, false, null);

    var result = service.addRoles(initial.employeeId(), List.of(gsi, bkyc));

    assertThat(result.entitlementValues()).containsExactly(gsi.entitlementValue(), bkyc.entitlementValue());
    assertThat(current)
      .extracting(assignment -> assignment.getRole().getEntitlementValue())
      .containsExactly(initial.iPassRoles().getFirst().entitlementValue(), bkyc.entitlementValue(), gsi.entitlementValue());
    assertThat(employee.getAccountStatus()).isEqualTo("DISABLED");
    verify(audit).record(eq(employee), eq("ROLE_ADDED"), eq(NOW), eq(NOW), any(), any());
    verify(audit).record(eq(employee), eq("ROLE_ADDED"), isNull(), eq(NOW), any(), any());
  }

  @Test
  void duplicateRoleInBatchIsRejectedBeforeAnyWrites() {
    var role = secondRole();
    assertThatThrownBy(() -> service.addRoles(initial.employeeId(), List.of(role, role)))
      .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.status()).isEqualTo(HttpStatus.BAD_REQUEST));
    verifyNoInteractions(employees, roles, assignments, locks, entityManager, audit);
  }

  @Test
  void repeatedRoleRefreshesMetadataButRetainsOriginalAssignmentTime() {
    existing();
    var assignment = kyc();
    snapshots(List.of(assignment));
    var r = initial.iPassRoles().get(0);
    when(assignments.existsById(assignment.getId())).thenReturn(true);
    when(roles.findById(r.entitlementValue())).thenReturn(Optional.of(assignment.getRole()));
    var changed =
        new RoleRequest(r.entitlementValue(), r.entitlementType(), r.displayName(), "Updated access description", true, false, true, NOW);
    service.addRoles(initial.employeeId(), List.of(changed));
    assertThat(assignment.getAssignedAt()).isEqualTo(r.assignedAt());
    assertThat(assignment.getRole().getRoleDescription()).isEqualTo("Updated access description");
    verify(entityManager, never()).persist(any());
    verify(audit).record(eq(employee), eq("ROLE_UPDATED"), isNull(), eq(NOW), any(), any());
  }

  @Test
  void identicalRepeatedRoleDoesNotDuplicateAssignmentOrAudit() {
    existing();
    var assignment = kyc();
    snapshots(List.of(assignment));
    var r = initial.iPassRoles().get(0);
    when(assignments.existsById(assignment.getId())).thenReturn(true);
    when(roles.findById(r.entitlementValue())).thenReturn(Optional.of(assignment.getRole()));
    service.addRoles(initial.employeeId(), List.of(r));
    verify(entityManager, never()).persist(any());
    verifyNoInteractions(audit);
  }

  @Test
  void removalBatchKeepsUnlistedRolesAndIsRepeatSafe() {
    existing();
    var kept = kyc();
    var bkyc = new RoleAssignmentEntity(employee, definition(secondRole()), NOW);
    var gsi = new RoleAssignmentEntity(employee,
        definition(new RoleRequest("00ggs68n75432uvwx", "roles", "GSI_ANALYST_QA", "GSI Analyst access", true, true, false, null)), null);
    List<RoleAssignmentEntity> current = new ArrayList<>(List.of(kept, bkyc, gsi));
    snapshots(current);
    for (var assignment : List.of(bkyc, gsi)) {
      when(assignments.findById(assignment.getId())).thenReturn(Optional.of(assignment), Optional.empty());
    }
    doAnswer(call -> {
      current.remove(call.getArgument(0));
      return null;
    }).when(assignments).delete(any(RoleAssignmentEntity.class));
    var ids = List.of(bkyc.getId().getEntitlementValue(), gsi.getId().getEntitlementValue());
    var removedAt = NOW.minusSeconds(3600);
    var request = new RemoveRoleRequest(ids, removedAt);

    var result = service.removeRoles(initial.employeeId(), request);
    var retry = service.removeRoles(initial.employeeId(), request);

    assertThat(retry).isEqualTo(result);
    assertThat(result.entitlementValues()).containsExactlyElementsOf(ids);
    assertThat(current).containsExactly(kept);
    assertThat(employee.getAccountStatus()).isEqualTo("ENABLED");
    verify(audit, times(2)).record(eq(employee), eq("ROLE_REMOVED"), eq(removedAt), eq(NOW), any(), any());
    verify(roles, never()).delete(any());
  }

  @Test
  void duplicateRemovalIsRejectedBeforeAnyWrites() {
    String id = secondRole().entitlementValue();
    var request = new RemoveRoleRequest(List.of(id, id), null);
    assertThatThrownBy(() -> service.removeRoles(initial.employeeId(), request))
      .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.status()).isEqualTo(HttpStatus.BAD_REQUEST));
    verifyNoInteractions(employees, roles, assignments, locks, entityManager, audit);
  }

  @Test
  void disableRetainsRolesAndRepeatedStatusKeepsTimestamp() {
    existing();
    var assignment = kyc();
    snapshots(List.of(assignment));
    var source = NOW.minusSeconds(3600);
    var first = service.status(initial.employeeId(), new StatusRequest("DISABLED", source));
    var repeated = service.status(initial.employeeId(), new StatusRequest("DISABLED", source));
    assertThat(repeated).isEqualTo(first);
    assertThat(first.statusChangedAt()).isEqualTo(NOW);
    assertThat(assignment.getAssignedAt()).isEqualTo(initial.iPassRoles().get(0).assignedAt());
    verify(audit, times(1)).record(eq(employee), eq("ACCOUNT_DISABLED"), eq(source), eq(NOW), any(), any());
  }

  @Test
  void enableRestoresUseOfRetainedRoles() {
    existing();
    employee.setAccountStatus("DISABLED");
    snapshots(List.of(kyc()));
    assertThat(service.status(initial.employeeId(), new StatusRequest("ENABLED", null)).userProfileStatus()).isEqualTo("ENABLED");
    verify(audit).record(eq(employee), eq("ACCOUNT_ENABLED"), isNull(), eq(NOW), any(), any());
    verifyNoInteractions(roles);
  }

  @Test
  void inactiveEmploymentCannotBeEnabled() {
    existing();
    employee.setAccountStatus("DISABLED");
    employee.setEmploymentStatus("TERMINATED");
    assertThatThrownBy(() -> service.status(initial.employeeId(), new StatusRequest("ENABLED", null))).isInstanceOf(ApiException.class);
    assertThat(employee.getAccountStatus()).isEqualTo("DISABLED");
    verifyNoInteractions(audit);
  }

  @Test
  void terminationRecordsFullSnapshotBeforeDeletingCurrentState() {
    existing();
    snapshots(List.of(kyc()));
    var source = NOW.minusSeconds(3600);
    var result = service.terminate(initial.employeeId(), new TerminateRequest(source));
    assertThat(result.terminatedAt()).isEqualTo(source);
    assertThat(result.processedAt()).isEqualTo(NOW);
    var before = ArgumentCaptor.forClass(AccountResponse.class);
    verify(audit).record(eq(employee), eq("ACCOUNT_TERMINATED"), eq(source), eq(NOW), before.capture(), isNull());
    assertThat(before.getValue().iPassRoles()).hasSize(1);
    verify(assignments).deleteForAccount(initial.employeeId());
    verify(employees).deleteById(initial.employeeId());
    verifyNoInteractions(roles);
  }

  @Test
  void repeatedTerminationReturnsOriginalRecordedTimes() {
    var previous = new AuditEventEntity();
    previous.setProcessedAt(NOW.minusSeconds(60));
    previous.setEffectiveAt(null);
    when(auditRepository.findFirstByEmployeeIdAndActionOrderByProcessedAtDescEventIdDesc(initial.employeeId(), "ACCOUNT_TERMINATED"))
      .thenReturn(Optional.of(previous));
    var result = service.terminate(initial.employeeId(), new TerminateRequest(NOW));
    assertThat(result.terminatedAt()).isNull();
    assertThat(result.processedAt()).isEqualTo(previous.getProcessedAt());
    verifyNoInteractions(audit);
  }

  @Test
  void missingAccountReturnsNotFoundInsteadOfCreatingOrRestoringIt() {
    assertThatThrownBy(() -> service.get(initial.employeeId()))
      .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.status()).isEqualTo(HttpStatus.NOT_FOUND));
    assertThatThrownBy(() -> service.addRoles(initial.employeeId(), List.of(secondRole()))).isInstanceOf(ApiException.class);
    assertThatThrownBy(() -> service.terminate(initial.employeeId(), new TerminateRequest(null))).isInstanceOf(ApiException.class);
    verifyNoInteractions(entityManager, audit);
  }
}
