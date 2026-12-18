package com.wu.pharos.uam.account.service;

import static com.wu.pharos.uam.account.service.AccountMapper.micros;
import com.wu.pharos.uam.account.dto.*;
import com.wu.pharos.uam.audit.service.AuditService;
import com.wu.pharos.uam.common.error.ApiException;
import com.wu.pharos.uam.persistence.entity.*;
import com.wu.pharos.uam.persistence.repository.*;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class AccountService {
  private final EmployeeRepository employees;
  private final RoleRepository roles;
  private final AssignmentRepository assignments;
  private final AuditRepository auditRepository;
  private final AuditService audit;
  private final AccountMapper mapper;
  private final TransactionLocks locks;
  private final EntityManager entityManager;
  private final Clock clock;

  public AccountService(EmployeeRepository employees, RoleRepository roles, AssignmentRepository assignments,
      AuditRepository auditRepository, AuditService audit, AccountMapper mapper, TransactionLocks locks, EntityManager entityManager,
      Clock clock) {
    this.employees = employees;
    this.roles = roles;
    this.assignments = assignments;
    this.auditRepository = auditRepository;
    this.audit = audit;
    this.mapper = mapper;
    this.locks = locks;
    this.entityManager = entityManager;
    this.clock = clock;
  }

  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public AccountPage list(int page, int size, String roleDisplayName) {
    var pageable = PageRequest.of(page, size,
        Sort.by(Sort.Order.asc("firstName").ignoreCase(), Sort.Order.asc("lastName").ignoreCase(), Sort.Order.asc("employeeId")));
    var found = roleDisplayName == null ? employees.findAllBy(pageable) : employees.findByRoleDisplayName(roleDisplayName, pageable);
    var ids = found.stream().map(EmployeeEntity::getEmployeeId).toList();
    var grouped = ids.isEmpty()
        ? Map.<String, List<RoleAssignmentEntity>>of()
        : assignments.findForAccounts(ids).stream().collect(Collectors.groupingBy(a -> a.getId().getEmployeeId()));
    return new AccountPage(found
          .stream()
          .map(e -> mapper.account(e, grouped.getOrDefault(e.getEmployeeId(), List.of())))
          .toList(), page, size, found.hasNext());
  }

  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public AccountResponse get(String employeeId) {
    return snapshot(existing(employeeId));
  }

  @Transactional(readOnly = true)
  public RolePage listRoles(int page, int size) {
    var found = roles.findAllBy(PageRequest.of(page, size, Sort.by("entitlementValue")));
    return new RolePage(found.stream().map(mapper::role).toList(), page, size, found.hasNext());
  }

  @Transactional
  public AccountResult create(CreateAccountRequest request) {
    validateProfile(request);
    Set<String> values = new HashSet<>();
    for (var role : request.iPassRoles()) {
      if (!values.add(role.entitlementValue())) {
        throw ApiException.invalid("Each entitlementValue must appear only once in iPassRoles.");
      }
    }
    locks.acquire("employee:" + request.employeeId());
    if (employees.existsById(request.employeeId())) {
      throw ApiException.invalid("Pharos account already exists. Use Update user details, Add role or Enable as appropriate.");
    }
    locks.acquire("okta:" + request.oktaAccountId());
    if (employees.existsByOktaAccountId(request.oktaAccountId())) {
      throw ApiException.invalid("Okta account is already linked to another employee.");
    }
    EmployeeEntity employee = new EmployeeEntity();
    employee.setEmployeeId(request.employeeId());
    employee.setOktaAccountId(request.oktaAccountId());
    employee.setAccountLifecycleId(UUID.randomUUID());
    employee.setAccountStatus("ENABLED");
    employee.setStatusChangedAt(now());
    mapper.apply(employee, request);
    entityManager.persist(employee);
    // Consistent ordering avoids deadlocks when two creations share several roles.
    for (var role : request.iPassRoles().stream().sorted(Comparator.comparing(RoleRequest::entitlementValue)).toList()) {
      RoleEntity definition = upsertRole(role);
      entityManager.persist(new RoleAssignmentEntity(employee, definition, micros(role.assignedAt())));
    }
    entityManager.flush();
    audit.record(employee, "ACCOUNT_CREATED", micros(request.employeeUpdatedAt()), employee.getStatusChangedAt(), null, snapshot(employee));
    return new AccountResult(employee.getEmployeeId(), "SUCCESS");
  }

  @Transactional
  public AccountResult update(String employeeId, UpdateAccountRequest request) {
    validateProfile(request);
    locks.acquire("employee:" + employeeId);
    EmployeeEntity employee = existing(employeeId);
    AccountResponse before = snapshot(employee);
    mapper.apply(employee, request);
    AccountResponse after = snapshot(employee);
    if (!before.equals(after)) {
      audit.record(employee, "PROFILE_UPDATED", micros(request.employeeUpdatedAt()), now(), before, after);
    }
    return new AccountResult(employeeId, "SUCCESS");
  }

  @Transactional
  public RoleResult addRoles(String employeeId, List<RoleRequest> requests) {
    List<String> entitlementValues = requests.stream().map(RoleRequest::entitlementValue).toList();
    validateDistinctRoleIds(entitlementValues);

    locks.acquire("employee:" + employeeId);
    EmployeeEntity employee = existing(employeeId);
    // Use the same lock order as account creation when batches share roles.
    for (RoleRequest request : requests.stream().sorted(Comparator.comparing(RoleRequest::entitlementValue)).toList()) {
      addRole(employee, request);
    }
    return new RoleResult(employeeId, entitlementValues, "SUCCESS");
  }

  private void addRole(EmployeeEntity employee, RoleRequest request) {
    // Lock the shared definition before obtaining the before snapshot.
    locks.acquire("role:" + request.entitlementValue());
    AccountResponse before = snapshot(employee);
    var id = new AssignmentId(employee.getEmployeeId(), request.entitlementValue());
    boolean alreadyAssigned = assignments.existsById(id);
    RoleEntity definition = upsertRole(request);
    if (!alreadyAssigned) {
      entityManager.persist(new RoleAssignmentEntity(employee, definition, micros(request.assignedAt())));
    }
    entityManager.flush();
    AccountResponse after = snapshot(employee);
    if (!before.equals(after)) {
      audit.record(employee, alreadyAssigned ? "ROLE_UPDATED" : "ROLE_ADDED", alreadyAssigned ? null : micros(request.assignedAt()), now(),
          before, after);
    }
  }

  @Transactional
  public RoleResult removeRoles(String employeeId, RemoveRoleRequest request) {
    List<String> entitlementValues = request.entitlementValues();
    validateDistinctRoleIds(entitlementValues);
    locks.acquire("employee:" + employeeId);
    EmployeeEntity employee = existing(employeeId);
    Instant removedAt = micros(request.removedAt());
    for (String entitlementValue : entitlementValues) {
      var assignment = assignments.findById(new AssignmentId(employeeId, entitlementValue));
      if (assignment.isPresent()) {
        AccountResponse before = snapshot(employee);
        assignments.delete(assignment.get());
        assignments.flush();
        audit.record(employee, "ROLE_REMOVED", removedAt, now(), before, snapshot(employee));
      }
    }
    return new RoleResult(employeeId, List.copyOf(entitlementValues), "SUCCESS");
  }

  @Transactional
  public StatusResult status(String employeeId, StatusRequest request) {
    locks.acquire("employee:" + employeeId);
    EmployeeEntity employee = existing(employeeId);
    if ("ENABLED".equals(request.userProfileStatus())
        && (!"ACTIVE".equals(employee.getEmploymentStatus()) || employee.getTerminationDate() != null)) {
      throw ApiException.invalid("Cannot enable this account: ACTIVE employment and null terminationDate are required.");
    }
    if (!employee.getAccountStatus().equals(request.userProfileStatus())) {
      AccountResponse before = snapshot(employee);
      employee.setAccountStatus(request.userProfileStatus());
      employee.setStatusChangedAt(now());
      audit.record(employee, "ENABLED".equals(request.userProfileStatus()) ? "ACCOUNT_ENABLED" : "ACCOUNT_DISABLED",
          micros(request.statusEffectiveAt()), employee.getStatusChangedAt(), before, snapshot(employee));
    }
    return new StatusResult(employeeId, employee.getAccountStatus(), employee.getStatusChangedAt(), "SUCCESS");
  }

  @Transactional
  public TerminateResult terminate(String employeeId, TerminateRequest request) {
    locks.acquire("employee:" + employeeId);
    var current = employees.findById(employeeId);
    if (current.isEmpty()) {
      var previous = auditRepository
        .findFirstByEmployeeIdAndActionOrderByProcessedAtDescEventIdDesc(employeeId, "ACCOUNT_TERMINATED")
        .orElseThrow(() -> notFound("No current account or previous termination record exists for employeeId " + employeeId + "."));
      return new TerminateResult(employeeId, previous.getEffectiveAt(), previous.getProcessedAt(), "SUCCESS");
    }
    EmployeeEntity employee = current.get();
    AccountResponse before = snapshot(employee);
    Instant processedAt = now();
    audit.record(employee, "ACCOUNT_TERMINATED", micros(request.terminatedAt()), processedAt, before, null);
    assignments.deleteForAccount(employeeId);
    // Bulk assignment deletion bypasses managed state; clear it before deleting the employee.
    entityManager.clear();
    employees.deleteById(employeeId);
    employees.flush();
    return new TerminateResult(employeeId, micros(request.terminatedAt()), processedAt, "SUCCESS");
  }

  private RoleEntity upsertRole(RoleRequest request) {
    locks.acquire("role:" + request.entitlementValue());
    RoleEntity role = roles.findById(request.entitlementValue()).orElseGet(RoleEntity::new);
    boolean fresh = role.getEntitlementValue() == null;
    mapper.apply(role, request);
    if (fresh) {
      entityManager.persist(role);
    }
    return role;
  }

  private EmployeeEntity existing(String employeeId) {
    return employees
      .findById(employeeId)
      .orElseThrow(() -> notFound("No Pharos account exists for employeeId " + employeeId + "."));
  }

  private AccountResponse snapshot(EmployeeEntity employee) {
    return mapper.account(employee, assignments.findForAccounts(List.of(employee.getEmployeeId())));
  }

  private Instant now() {
    return micros(clock.instant());
  }

  private static void validateDistinctRoleIds(List<String> entitlementValues) {
    if (new HashSet<>(entitlementValues).size() != entitlementValues.size()) {
      throw ApiException.invalid("Each entitlementValue must appear only once in the role array.");
    }
  }

  private void validateProfile(EmployeeProfile profile) {
    if ("VNDLY".equals(profile.sourceSystem()) && "Contractor".equals(profile.employeeClass())
        && (profile.supplier() == null || profile.supplier().isBlank())) {
      throw ApiException.invalid("supplier cannot be null or blank when sourceSystem is VNDLY and employeeClass is Contractor.");
    }
  }

  private static ApiException notFound(String message) {
    return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", message);
  }
}
