package com.wu.pharos.uam.ingestion.repository;

import com.wu.pharos.uam.common.error.ApiException;
import com.wu.pharos.uam.ingestion.model.EmployeeEvent;
import com.wu.pharos.uam.ingestion.service.EventValidator;
import com.wu.pharos.uam.persistence.entity.EmployeeEntity;
import com.wu.pharos.uam.persistence.entity.EmployeeRoleAssignmentEntity;
import com.wu.pharos.uam.persistence.entity.IpassEventEntity;
import com.wu.pharos.uam.persistence.entity.IpassRoleEntity;
import com.wu.pharos.uam.persistence.repository.EmployeeRepository;
import com.wu.pharos.uam.persistence.repository.EmployeeRoleAssignmentRepository;
import com.wu.pharos.uam.persistence.repository.IpassEventRepository;
import com.wu.pharos.uam.persistence.repository.IpassRoleRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Repository
public class UamRepository {
  private final EmployeeRepository employees;
  private final IpassRoleRepository roles;
  private final EmployeeRoleAssignmentRepository assignments;
  private final IpassEventRepository events;
  private final EntityManager entityManager;
  private final ObjectMapper mapper;

  public UamRepository(EmployeeRepository employees, IpassRoleRepository roles, EmployeeRoleAssignmentRepository assignments,
      IpassEventRepository events, EntityManager entityManager, ObjectMapper mapper) {
    this.employees = employees;
    this.roles = roles;
    this.assignments = assignments;
    this.events = events;
    this.entityManager = entityManager;
    this.mapper = mapper;
  }

  public record EventRow(String status, boolean payloadMatches) {}

  public record RoleRow(UUID id) {}

  public void receive(EmployeeEvent event) {
    events.receive(event.eventId(), event.eventType().name(), event.employeeId(), text(event.user(), "oktaAccountId"),
        event.eventEffectiveAt(), event.payload().toString());
  }

  public EventRow event(EmployeeEvent event, boolean lock) {
    IpassEventEntity receipt =
        (lock ? events.findLocked(event.eventId()) : events.findById(event.eventId())).orElseThrow(UamRepository::notFound);
    return new EventRow(receipt.getProcessingStatus(), events.payloadMatches(event.eventId(), event.payload().toString()));
  }

  public void lockEmployee(String employeeId) {
    lock("employee:" + employeeId);
  }

  // Transaction-scoped locks also protect first-time inserts, where no row exists to lock yet.
  private void lock(String key) {
    entityManager
      .createNativeQuery("SELECT true FROM pg_advisory_xact_lock(hashtextextended(:key, 0))")
      .setParameter("key", key)
      .getSingleResult();
  }

  public String status(String employeeId) {
    return employees.findById(employeeId).map(EmployeeEntity::getEmploymentStatus).orElse(null);
  }

  public void saveProfile(EmployeeEvent event) {
    JsonNode user = event.user();
    String account = text(user, "oktaAccountId");
    lock("account:" + account);
    EmployeeEntity employee = employees.findById(event.employeeId()).orElseGet(EmployeeEntity::new);
    if (employee.getOktaAccountId() != null && !employee.getOktaAccountId().equals(account)) {
      throw ApiException.conflict("ACCOUNT_IDENTITY_CONFLICT", "Employee is already linked to a different Okta account");
    }
    if (employees.existsByOktaAccountIdAndEmployeeIdNot(account, event.employeeId())) {
      throw ApiException.conflict("ACCOUNT_IDENTITY_CONFLICT", "Okta account is already linked to another employee");
    }
    employee.setEmployeeId(event.employeeId());
    employee.setOktaAccountId(text(user, "oktaAccountId"));
    employee.setSourceSystem(text(user, "sourceSystem"));
    employee.setFirstName(text(user, "firstName"));
    employee.setMiddleName(text(user, "middleName"));
    employee.setLastName(text(user, "lastName"));
    employee.setEmail(text(user, "email"));
    employee.setEmploymentStatus(text(user, "employmentStatus"));
    employee.setEmployeeClass(text(user, "employeeClass"));
    employee.setSupplier(text(user, "supplier"));
    employee.setCompanyName(text(user, "companyName"));
    employee.setCountry(text(user, "country"));
    employee.setBusinessUnit(text(user, "businessUnit"));
    employee.setCity(text(user, "city"));
    employee.setHireDate(EventValidator.date(user, "hireDate"));
    employee.setTerminationDate(null);
    employee.setEmployeeLastSyncedAt(EventValidator.timestamp(user, "employeeLastSyncedAt"));
    JsonNode manager = user.get("manager");
    employee.setManagerEmployeeId(text(manager, "employeeId"));
    employee.setManagerFirstName(text(manager, "firstName"));
    employee.setManagerMiddleName(text(manager, "middleName"));
    employee.setManagerLastName(text(manager, "lastName"));
    JsonNode job = user.get("jobDetails");
    employee.setDepartment(text(job, "department"));
    employee.setJobCode(text(job, "jobCode"));
    employee.setJobTitle(text(job, "jobTitle"));
    employee.setJobFamilyGroup(text(job, "jobFamilyGroup"));
    employee.setJobFamily(text(job, "jobFamily"));
    if (entityManager.contains(employee)) {
      return;
    }
    entityManager.persist(employee);
  }

  public void terminate(EmployeeEvent event) {
    EmployeeEntity employee = employees.findById(event.employeeId()).orElseGet(EmployeeEntity::new);
    employee.setEmployeeId(event.employeeId());
    employee.setEmploymentStatus("TERMINATED");
    if (event.user().hasNonNull("terminationDate")) {
      employee.setTerminationDate(EventValidator.date(event.user(), "terminationDate"));
    }
    if (!entityManager.contains(employee)) {
      entityManager.persist(employee);
    }
  }

  public RoleRow upsertRole(JsonNode source) {
    String entitlement = text(source, "entitlementValue");
    lock("role:" + entitlement);
    IpassRoleEntity role = roles.findByEntitlementValue(entitlement).orElseGet(IpassRoleEntity::new);
    if (role.getRoleId() != null && !role.getRoleName().equals(text(source, "roleName"))) {
      throw ApiException.conflict("ROLE_IDENTITY_CONFLICT", "Existing entitlement has a different roleName; review the role definition");
    }
    role.setEntitlementValue(text(source, "entitlementValue"));
    role.setEntitlementType(text(source, "entitlementType"));
    role.setRoleName(text(source, "roleName"));
    role.setDisplayName(text(source, "displayName"));
    role.setRoleDescription(text(source, "roleDescription"));
    role.setIsPharosGroup(source.get("isPharosGroup").asBoolean());
    role.setIsAvailableForRequest(source.get("isAvailableForRequest").asBoolean());
    role.setIsPrivileged(source.get("isPrivileged").asBoolean());
    return new RoleRow(roles.save(role).getRoleId());
  }

  public void retainOrCreateAssignment(EmployeeEvent event, UUID roleId, JsonNode source, Instant observedAt) {
    Optional<EmployeeRoleAssignmentEntity> current =
        assignments.findByEmployeeEmployeeIdAndRoleRoleIdAndRemovalObservedAtIsNull(event.employeeId(), roleId);
    Instant assignedAt =
        source.hasNonNull("assignedAt") ? EventValidator.timestamp(source, "assignedAt").truncatedTo(ChronoUnit.MICROS) : null;
    if (current.isPresent()) {
      // A missing source date does not erase a previously supplied date.
      if (assignedAt != null) {
        current.get().setAssignedAt(assignedAt);
      }
      return;
    }
    EmployeeRoleAssignmentEntity assignment = new EmployeeRoleAssignmentEntity();
    assignment.setEmployee(employees.getReferenceById(event.employeeId()));
    assignment.setRole(roles.getReferenceById(roleId));
    assignment.setAssignedAt(assignedAt);
    assignment.setFirstObservedAt(observedAt);
    assignment.setAssignmentEvent(events.getReferenceById(event.eventId()));
    assignments.save(assignment);
  }

  public void reconcile(EmployeeEvent event, Instant observedAt) {
    Set<String> retained = new HashSet<>();
    event
      .user()
      .get("iPassRoles")
      .forEach(role -> retained.add(text(role, "entitlementValue")));
    for (EmployeeRoleAssignmentEntity assignment :
        assignments.findByEmployeeEmployeeIdAndRemovalObservedAtIsNullOrderByAssignmentId(event.employeeId())) {
      if (!retained.contains(assignment.getRole().getEntitlementValue())) {
        close(assignment, event, observedAt);
      }
    }
  }

  public void terminateAssignments(EmployeeEvent event, Instant observedAt) {
    assignments
      .findByEmployeeEmployeeIdAndRemovalObservedAtIsNullOrderByAssignmentId(event.employeeId())
      .forEach(assignment -> close(assignment, event, observedAt));
  }

  private void close(EmployeeRoleAssignmentEntity assignment, EmployeeEvent event, Instant observedAt) {
    assignment.setRemovalObservedAt(observedAt);
    assignment.setRemovalEvent(events.getReferenceById(event.eventId()));
  }

  public void applied(EmployeeEvent event) {
    IpassEventEntity receipt = events.findById(event.eventId()).orElseThrow(UamRepository::notFound);
    receipt.setProcessingStatus("APPLIED");
    receipt.setErrorCode(null);
    receipt.setErrorMessage(null);
  }

  public void failed(EmployeeEvent event, String code, String message) {
    IpassEventEntity receipt = events.findLocked(event.eventId()).orElseThrow(UamRepository::notFound);
    if (!"APPLIED".equals(receipt.getProcessingStatus())) {
      receipt.setProcessingStatus("FAILED");
      receipt.setErrorCode(code);
      receipt.setErrorMessage(message);
    }
  }

  public JsonNode employee(String employeeId, boolean includeHistory) {
    EmployeeEntity employee = employees.findById(employeeId).orElseThrow(UamRepository::notFound);
    List<EmployeeRoleAssignmentEntity> found = includeHistory
        ? assignments.findByEmployeeEmployeeIdOrderByAssignmentId(employeeId)
        : assignments.findByEmployeeEmployeeIdAndRemovalObservedAtIsNullOrderByAssignmentId(employeeId);
    Map<String, Object> profile = new LinkedHashMap<>();
    profile.put("employee_id", employee.getEmployeeId());
    profile.put("okta_account_id", employee.getOktaAccountId());
    profile.put("source_system", employee.getSourceSystem());
    profile.put("first_name", employee.getFirstName());
    profile.put("middle_name", employee.getMiddleName());
    profile.put("last_name", employee.getLastName());
    profile.put("email", employee.getEmail());
    profile.put("employment_status", employee.getEmploymentStatus());
    profile.put("hire_date", employee.getHireDate());
    profile.put("termination_date", employee.getTerminationDate());
    profile.put("employee_class", employee.getEmployeeClass());
    profile.put("company_name", employee.getCompanyName());
    profile.put("country", employee.getCountry());
    profile.put("business_unit", employee.getBusinessUnit());
    profile.put("city", employee.getCity());
    profile.put("manager_employee_id", employee.getManagerEmployeeId());
    profile.put("manager_first_name", employee.getManagerFirstName());
    profile.put("manager_middle_name", employee.getManagerMiddleName());
    profile.put("manager_last_name", employee.getManagerLastName());
    profile.put("supplier", employee.getSupplier());
    profile.put("department", employee.getDepartment());
    profile.put("job_code", employee.getJobCode());
    profile.put("job_title", employee.getJobTitle());
    profile.put("job_family_group", employee.getJobFamilyGroup());
    profile.put("job_family", employee.getJobFamily());
    profile.put("employee_last_synced_at", employee.getEmployeeLastSyncedAt());
    profile.put("created_at", employee.getCreatedAt());
    profile.put("updated_at", employee.getUpdatedAt());
    List<Map<String, Object>> views = found.stream().map(assignment -> {
      IpassRoleEntity role = assignment.getRole();
      Map<String, Object> view = new LinkedHashMap<>();
      view.put("assignmentId", assignment.getAssignmentId());
      view.put("assignmentEventId", assignment.getAssignmentEvent().getEventId());
      view.put("removalEventId", assignment.getRemovalEvent() == null ? null : assignment.getRemovalEvent().getEventId());
      view.put("entitlementValue", role.getEntitlementValue());
      view.put("entitlementType", role.getEntitlementType());
      view.put("roleName", role.getRoleName());
      view.put("displayName", role.getDisplayName());
      view.put("roleDescription", role.getRoleDescription());
      view.put("isPharosGroup", role.getIsPharosGroup());
      view.put("isAvailableForRequest", role.getIsAvailableForRequest());
      view.put("isPrivileged", role.getIsPrivileged());
      view.put("assignedAt", assignment.getAssignedAt());
      view.put("firstObservedAt", assignment.getFirstObservedAt());
      view.put("removalObservedAt", assignment.getRemovalObservedAt());
      view.put("assignmentStatus", assignment.getRemovalObservedAt() == null ? "PROVISIONED" : "REMOVED");
      return view;
    }).toList();
    return mapper.valueToTree(Map.of("employee", profile, "assignments", views));
  }

  public JsonNode event(UUID id) {
    IpassEventEntity receipt = events.findById(id).orElseThrow(UamRepository::notFound);
    Map<String, Object> view = new LinkedHashMap<>();
    view.put("eventId", receipt.getEventId());
    view.put("eventType", receipt.getEventType());
    view.put("employeeId", receipt.getEmployeeId());
    view.put("oktaAccountId", receipt.getOktaAccountId());
    view.put("eventEffectiveAt", receipt.getEventEffectiveAt());
    view.put("receivedAt", receipt.getReceivedAt());
    view.put("payload", mapper.readTree(receipt.getPayload()));
    view.put("processingStatus", receipt.getProcessingStatus());
    view.put("errorCode", receipt.getErrorCode());
    view.put("errorMessage", receipt.getErrorMessage());
    return mapper.valueToTree(view);
  }

  private static String text(JsonNode node, String name) {
    return node.hasNonNull(name) ? node.get(name).asString() : null;
  }

  private static ApiException notFound() {
    return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Record not found");
  }
}
