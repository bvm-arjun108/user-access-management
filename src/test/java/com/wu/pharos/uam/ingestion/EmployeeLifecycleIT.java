package com.wu.pharos.uam.ingestion;

import static org.assertj.core.api.Assertions.*;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class EmployeeLifecycleIT {
  @LocalServerPort
  int port;
  @Autowired
  ObjectMapper mapper;
  @Autowired
  JdbcTemplate jdbc;
  private final HttpClient http = HttpClient.newHttpClient();
  private ObjectNode initial;

  @BeforeEach
  void setup() throws Exception {
    String db = jdbc.queryForObject("SELECT current_database()", String.class);
    if (db == null || !db.endsWith("_test")) {
      throw new IllegalStateException("Integration tests require a dedicated database ending _test");
    }
    jdbc.execute(
        "TRUNCATE pharos_uam.employee_role_assignment,pharos_uam.employee,pharos_uam.ipass_role,pharos_uam."
        + "ipass_event RESTART IDENTITY CASCADE");
    initial = (ObjectNode) mapper.readTree(getClass().getResourceAsStream("/provision.json"));
    initial.put("eventId", UUID.randomUUID().toString());
  }

  record Reply(int status, JsonNode body) {}

  private Reply post(ObjectNode payload) throws Exception {
    HttpResponse<String> r = http.send(HttpRequest
          .newBuilder(URI.create("http://localhost:" + port + "/api/v1/ipass/events"))
          .header("Content-Type", "application/json")
          .POST(HttpRequest.BodyPublishers.ofString(payload.toString()))
          .build(), HttpResponse.BodyHandlers.ofString());
    return new Reply(r.statusCode(), mapper.readTree(r.body()));
  }

  private ObjectNode next(String type) {
    ObjectNode p = initial.deepCopy();
    p.put("eventId", UUID.randomUUID().toString());
    p.put("eventType", type);
    return p;
  }

  private ObjectNode termination() {
    ObjectNode p = next("USER_TERMINATED");
    p.put("eventEffectiveAt", "2026-08-31T17:00:00Z");
    p.set("user",
        mapper.createObjectNode().put("employeeId", "WU100482").put("employmentStatus", "TERMINATED").put("terminationDate", "2026-08-31"));
    return p;
  }

  private long active() {
    return jdbc.queryForObject("SELECT count(*) FROM pharos_uam.employee_role_assignment WHERE removal_observed_at IS NULL", Long.class);
  }

  @Test
  void lifecyclePreservesAssignmentHistory() throws Exception {
    Reply first = post(initial);
    assertThat(first.status()).isEqualTo(200);
    assertThat(active()).isEqualTo(3);
    assertThat(first.body().size()).isEqualTo(2);
    assertThat(jdbc.queryForObject("SELECT processing_status FROM pharos_uam.ipass_event WHERE event_id=?", String.class,
        UUID.fromString(initial.get("eventId").asString())))
      .isEqualTo("APPLIED");
    assertThat(first.body().get("status").asString()).isEqualTo("SUCCESS");
    ObjectNode update = next("USER_UPDATED");
    ((ArrayNode) update.get("user").get("iPassRoles")).remove(1);
    assertThat(post(update).status()).isEqualTo(200);
    assertThat(active()).isEqualTo(2);
    ObjectNode add = next("USER_UPDATED");
    ArrayNode roles = (ArrayNode) add.get("user").get("iPassRoles");
    roles.remove(1);
    ObjectNode role = (ObjectNode) roles.get(0).deepCopy();
    role.put("entitlementValue", "00g6k2p4s9X5yBcDe0h7");
    role.put("roleName", "APP_Pharos_Prod_GDD_Analyst");
    role.put("roleDescription", "GDD Analyst");
    roles.add(role);
    add.put("eventEffectiveAt", "2026-07-30T11:00:00Z");
    assertThat(post(add).status()).isEqualTo(200);
    assertThat(active()).isEqualTo(3);
    assertThat(post(termination()).status()).isEqualTo(200);
    assertThat(active()).isZero();
    assertThat(jdbc.queryForObject("SELECT employment_status FROM pharos_uam.employee", String.class)).isEqualTo("TERMINATED");
    assertThat(jdbc.queryForObject("SELECT count(*) FROM pharos_uam.employee_role_assignment", Long.class)).isEqualTo(4);
    assertThat(jdbc.queryForObject("SELECT count(*) FROM pharos_uam.ipass_role", Long.class)).isEqualTo(4);
    assertThat(jdbc.queryForObject("SELECT count(*) FROM pharos_uam.ipass_event WHERE processing_status='APPLIED'", Long.class)).isEqualTo(
        4);
  }

  @Test
  void duplicateAndChangedPayloadAreDifferent() throws Exception {
    Reply first = post(initial);
    Reply duplicate = post(initial);
    assertThat(duplicate.status()).isEqualTo(200);
    assertThat(duplicate.body()).isEqualTo(first.body());
    ((ObjectNode) initial.get("user")).put("city", "New York");
    assertThat(post(initial).status()).isEqualTo(400);
    assertThat(active()).isEqualTo(3);
  }

  @Test
  void missingManagerFailsWithoutPartialState() throws Exception {
    ((ObjectNode) initial.get("user")).putNull("manager");
    assertThat(post(initial).status()).isEqualTo(400);
    assertThat(active()).isZero();
    assertThat(jdbc.queryForObject("SELECT count(*) FROM pharos_uam.employee", Long.class)).isZero();
    assertThat(jdbc.queryForObject("SELECT processing_status FROM pharos_uam.ipass_event", String.class)).isEqualTo("FAILED");
  }

  @Test
  void roleConflictRollsBackProfileAndOtherRoleChanges() throws Exception {
    post(initial);
    ObjectNode update = next("USER_UPDATED");
    ((ObjectNode) update.get("user")).put("city", "New York");
    ((ObjectNode) update.get("user").get("iPassRoles").get(2)).put("roleName", "APP_Pharos_Prod_BKYC_Reviewer");
    assertThat(post(update).status()).isEqualTo(400);
    assertThat(jdbc.queryForObject("SELECT city FROM pharos_uam.employee", String.class)).isEqualTo("Denver");
    assertThat(active()).isEqualTo(3);
  }

  @Test
  void finalRoleRemovalAndFreshAssignment() throws Exception {
    post(initial);
    ObjectNode empty = next("USER_UPDATED");
    ((ObjectNode) empty.get("user")).putArray("iPassRoles");
    assertThat(post(empty).status()).isEqualTo(200);
    assertThat(active()).isZero();
    var read = http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/employees/WU100482")).GET().build(),
        HttpResponse.BodyHandlers.ofString());
    assertThat(read.statusCode()).isEqualTo(200);
    JsonNode employee = mapper.readTree(read.body());
    assertThat(employee.get("employee").get("employment_status").asString()).isEqualTo("ACTIVE");
    assertThat(employee.get("employee").get("okta_account_id").asString()).isEqualTo(initial.get("user").get("oktaAccountId").asString());
    assertThat(employee.get("assignments").size()).isZero();
    assertThat(jdbc.queryForObject("SELECT count(*) FROM pharos_uam.employee_role_assignment WHERE removal_observed_at IS NOT NULL",
        Long.class))
      .isEqualTo(3);
    var history = http.send(HttpRequest
          .newBuilder(URI.create("http://localhost:" + port + "/api/v1/employees/WU100482?includeHistory=true"))
          .GET()
          .build(), HttpResponse.BodyHandlers.ofString());
    assertThat(history.statusCode()).isEqualTo(200);
    JsonNode historicalAssignments = mapper.readTree(history.body()).get("assignments");
    assertThat(historicalAssignments.size()).isEqualTo(3);
    for (JsonNode assignment : historicalAssignments) {
      assertThat(assignment.get("assignmentStatus").asString()).isEqualTo("REMOVED");
      assertThat(assignment.get("removalObservedAt").isNull()).isFalse();
    }
    ObjectNode reassign = next("USER_UPDATED");
    reassign.put("eventEffectiveAt", "2026-08-12T12:00:00Z");
    ArrayNode roles = ((ObjectNode) reassign.get("user")).putArray("iPassRoles");
    ObjectNode role = (ObjectNode) initial.get("user").get("iPassRoles").get(0).deepCopy();
    roles.add(role);
    assertThat(post(reassign).status()).isEqualTo(200);
    assertThat(active()).isEqualTo(1);
    var restored = http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/employees/WU100482")).GET().build(),
        HttpResponse.BodyHandlers.ofString());
    assertThat(mapper.readTree(restored.body()).get("assignments").size()).isEqualTo(1);
    var all = http.send(HttpRequest
          .newBuilder(URI.create("http://localhost:" + port + "/api/v1/employees/WU100482?includeHistory=true"))
          .GET()
          .build(), HttpResponse.BodyHandlers.ofString());
    assertThat(mapper.readTree(all.body()).get("assignments").size()).isEqualTo(4);
    var invalid = http.send(HttpRequest
          .newBuilder(URI.create("http://localhost:" + port + "/api/v1/employees/WU100482?includeHistory=invalid"))
          .GET()
          .build(), HttpResponse.BodyHandlers.ofString());
    assertThat(invalid.statusCode()).isEqualTo(400);
    assertThat(jdbc.queryForObject("SELECT count(*) FROM pharos_uam.employee_role_assignment", Long.class)).isEqualTo(4);
  }

  @Test
  void terminationBeforeProvisioningAndApprovedRestoration() throws Exception {
    assertThat(post(termination()).status()).isEqualTo(200);
    assertThat(post(next("USER_UPDATED")).status()).isEqualTo(400);
    ObjectNode restore = next("USER_PROVISIONED");
    restore.put("eventEffectiveAt", "2026-09-02T09:00:00Z");
    assertThat(post(restore).status()).isEqualTo(200);
    assertThat(jdbc.queryForObject("SELECT employment_status FROM pharos_uam.employee", String.class)).isEqualTo("ACTIVE");
    assertThat(jdbc.queryForObject("SELECT termination_date FROM pharos_uam.employee", java.sql.Date.class)).isNull();
  }

  @Test
  void terminationIgnoresRoleAndManagerGarbage() throws Exception {
    post(initial);
    ObjectNode p = termination();
    ((ObjectNode) p.get("user")).put("iPassRoles", "not a list").putNull("manager");
    Reply response = post(p);
    assertThat(response.status()).isEqualTo(200);
    assertThat(active()).isZero();
    assertThat(response.body().get("status").asString()).isEqualTo("SUCCESS");
  }

  @Test
  void concurrentIdenticalDeliveriesCreateOneSetOfAssignments() throws Exception {
    List<CompletableFuture<Reply>> calls = new ArrayList<>();
    for (int i = 0; i < 5; i++) {
      calls.add(CompletableFuture.supplyAsync(() -> {
        try {
          return post(initial);
        } catch (Exception e) {
          throw new RuntimeException(e);
        }
      }));
    }
    var replies = calls.stream().map(CompletableFuture::join).toList();
    assertThat(replies).allMatch(r -> r.status() == 200);
    assertThat(replies).allMatch(r -> r.body().get("status").asString().equals("SUCCESS"));
    assertThat(jdbc.queryForObject("SELECT count(*) FROM pharos_uam.ipass_event WHERE processing_status='APPLIED'", Long.class)).isEqualTo(
        1);
    assertThat(active()).isEqualTo(3);
  }

  @Test
  void failedEventCanBeRetriedAfterDependencyIsCorrected() throws Exception {
    post(initial);
    ObjectNode update = next("USER_UPDATED");
    ((ObjectNode) update.get("user").get("iPassRoles").get(0)).put("roleName", "APP_Pharos_Prod_KYC_Reviewer");
    assertThat(post(update).status()).isEqualTo(400);
    jdbc.update("UPDATE pharos_uam.ipass_role SET role_name='APP_Pharos_Prod_KYC_Reviewer' WHERE entitlement_value='00g8n4q2r6T9vWxYz0h7'");
    assertThat(post(update).status()).isEqualTo(200);
    assertThat(jdbc.queryForObject("SELECT processing_status FROM pharos_uam.ipass_event WHERE event_id=?", String.class,
        UUID.fromString(update.get("eventId").asString())))
      .isEqualTo("APPLIED");
  }

  @Test
  void databaseRejectsDuplicateAccountsRolesAndCurrentAssignments() throws Exception {
    assertThat(post(initial).status()).isEqualTo(200);
    assertThatThrownBy(() -> jdbc.update(
        "INSERT INTO pharos_uam.employee(employee_id,okta_account_id,employment_status) "
        + "SELECT 'OTHER',okta_account_id,'TERMINATED' FROM pharos_uam.employee LIMIT 1"))
      .isInstanceOf(org.springframework.dao.DuplicateKeyException.class);
    assertThatThrownBy(() -> jdbc.update(
        "INSERT INTO pharos_uam.ipass_role(entitlement_value,entitlement_type,role_name,display_name,"
        + "role_description,is_pharos_group,is_available_for_request,is_privileged) "
        + "SELECT entitlement_value,entitlement_type,role_name,display_name,"
        + "role_description,is_pharos_group,is_available_for_request,is_privileged FROM pharos_uam.ipass_role LIMIT 1"))
      .isInstanceOf(org.springframework.dao.DuplicateKeyException.class);
    assertThatThrownBy(() -> jdbc.update(
        "INSERT INTO pharos_uam.employee_role_assignment(employee_id,role_id,first_observed_at,assignment_event_id) "
        + "SELECT employee_id,role_id,first_observed_at,assignment_event_id "
        + "FROM pharos_uam.employee_role_assignment WHERE removal_observed_at IS NULL LIMIT 1"))
      .isInstanceOf(org.springframework.dao.DuplicateKeyException.class);
    assertThat(active()).isEqualTo(3);
  }

  @Test
  void assignmentRequiresAnExistingEmployee() throws Exception {
    assertThat(post(initial).status()).isEqualTo(200);
    assertThatThrownBy(() -> jdbc.update("INSERT INTO pharos_uam.employee_role_assignment(employee_id,role_id,first_observed_at,assignment_event_id) "
        + "SELECT ?,role_id,now(),? FROM pharos_uam.ipass_role LIMIT 1", "MISSING-EMPLOYEE",
        UUID.fromString(initial.get("eventId").asString())))
      .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class)
      .hasMessageContaining("fk_employee_role_employee");
  }

  @Test
  void employeeCannotSwitchToAnotherOktaAccount() throws Exception {
    assertThat(post(initial).status()).isEqualTo(200);
    ObjectNode second = next("USER_UPDATED");
    ((ObjectNode) second.get("user")).put("oktaAccountId", "00u-second");
    assertThat(post(second).status()).isEqualTo(400);
    assertThat(active()).isEqualTo(3);
    assertThat(jdbc.queryForObject("SELECT okta_account_id FROM pharos_uam.employee", String.class))
      .isEqualTo(initial.get("user").get("oktaAccountId").asString());
  }

  @Test
  void accountCannotMoveToAnotherEmployee() throws Exception {
    post(initial);
    ObjectNode other = next("USER_PROVISIONED");
    ((ObjectNode) other.get("user")).put("employeeId", "OTHER-EMPLOYEE");
    Reply result = post(other);
    assertThat(result.status()).isEqualTo(400);
    assertThat(result.body().get("code").asString()).isEqualTo("ACCOUNT_IDENTITY_CONFLICT");
    assertThat(jdbc.queryForObject("SELECT count(*) FROM pharos_uam.employee", Long.class)).isEqualTo(1);
  }

  @Test
  void flagsAreSharedRoleMetadataNotAccessGrants() throws Exception {
    post(initial);
    ObjectNode update = next("USER_UPDATED");
    ObjectNode role = (ObjectNode) update.get("user").get("iPassRoles").get(0);
    role.put("isAvailableForRequest", false).put("isPrivileged", true);
    assertThat(post(update).status()).isEqualTo(200);
    assertThat(active()).isEqualTo(3);
    assertThat(jdbc.queryForObject("SELECT is_privileged FROM pharos_uam.ipass_role WHERE entitlement_value='00g8n4q2r6T9vWxYz0h7'",
        Boolean.class))
      .isTrue();
  }

  @Test
  void removedAssignmentsNeverDeleteSharedRoles() throws Exception {
    post(initial);
    ObjectNode update = next("USER_UPDATED");
    ((ObjectNode) update.get("user")).putArray("iPassRoles");
    post(update);
    assertThat(active()).isZero();
    assertThat(jdbc.queryForObject("SELECT count(*) FROM pharos_uam.ipass_role", Long.class)).isEqualTo(3);
  }

  @Test
  void terminationAndRestorationPreserveOtherEmployeesAssignments() throws Exception {
    assertThat(post(initial).status()).isEqualTo(200);
    ObjectNode other = next("USER_PROVISIONED");
    ((ObjectNode) other.get("user")).put("employeeId", "OTHER").put("oktaAccountId", "00u-other");
    assertThat(post(other).status()).isEqualTo(200);
    assertThat(post(termination()).status()).isEqualTo(200);
    assertThat(active()).isEqualTo(3);
    ObjectNode restore = next("USER_PROVISIONED");
    restore.put("eventEffectiveAt", "2026-09-02T09:00:00Z");
    assertThat(post(restore).status()).isEqualTo(200);
    assertThat(active()).isEqualTo(6);
    assertThat(jdbc.queryForObject("SELECT count(*) FROM pharos_uam.employee_role_assignment WHERE employee_id='OTHER' AND removal_observed_at IS "
        + "NULL", Long.class))
      .isEqualTo(3);
  }

  @Test
  void identicalAccountSnapshotReusesAccountAndRoles() throws Exception {
    assertThat(post(initial).status()).isEqualTo(200);
    assertThat(post(next("USER_UPDATED")).status()).isEqualTo(200);
    assertThat(active()).isEqualTo(3);
    assertThat(jdbc.queryForObject("SELECT count(*) FROM pharos_uam.employee", Long.class)).isEqualTo(1);
    assertThat(jdbc.queryForObject("SELECT count(*) FROM pharos_uam.ipass_role", Long.class)).isEqualTo(3);
  }

  @Test
  void employeeReadIncludesOktaIdAndEntitlements() throws Exception {
    post(initial);
    var response = http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/employees/WU100482")).GET().build(),
        HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).isEqualTo(200);
    JsonNode body = mapper.readTree(response.body());
    assertThat(body.has("accounts")).isFalse();
    JsonNode account = body;
    assertThat(account.get("assignments").size()).isEqualTo(3);
    UUID.fromString(account.get("assignments").get(0).get("assignmentId").asString());
    assertThat(jdbc.queryForObject("SELECT okta_account_id FROM pharos_uam.employee LIMIT 1", String.class))
      .isEqualTo(initial.get("user").get("oktaAccountId").asString());
    assertThat(jdbc.queryForObject("SELECT role_id FROM pharos_uam.ipass_role LIMIT 1", UUID.class)).isNotNull();
    assertThat(response.body()).doesNotContain("permissionMappingStatus", "authorizationEligible", "permission_mapping_status");
    assertThat(account.get("assignments").get(0).has("owners")).isFalse();
    assertThat(body.get("employee").get("manager_first_name").asString()).isEqualTo("Maya");
    assertThat(body.get("employee").get("employee_class").asString()).isEqualTo("Employee");
    assertThat(body.get("employee").has("manager_display_name")).isFalse();
  }

  @Test
  void eventLookupContainsOnlyIngestionDetails() throws Exception {
    post(initial);
    var response = http.send(HttpRequest
          .newBuilder(URI.create("http://localhost:" + port + "/api/v1/ipass/events/" + initial.get("eventId").asString()))
          .GET()
          .build(), HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).isEqualTo(200);
    JsonNode body = mapper.readTree(response.body());
    assertThat(body.get("processingStatus").asString()).isEqualTo("APPLIED");
    assertThat(body.has("processedAt")).isFalse();
    assertThat(body.has("warnings")).isFalse();
    assertThat(response.body()).doesNotContain("ROLE_MAPPING_PENDING");
  }

  @Test
  void timestampsAreUpdatedByApplicationWithoutTriggers() throws Exception {
    assertThat(jdbc.queryForObject("SELECT count(*) FROM pg_trigger t JOIN pg_class c ON c.oid=t.tgrelid JOIN pg_namespace n ON n.oid=c."
        + "relnamespace WHERE n.nspname='pharos_uam' AND NOT t.tgisinternal", Long.class))
      .isZero();
    assertThat(post(initial).status()).isEqualTo(200);
    String times =
        "SELECT e.updated_at,r.updated_at FROM pharos_uam.employee e " + "CROSS JOIN pharos_uam.ipass_role r "
        + "WHERE r.entitlement_value='00g8n4q2r6T9vWxYz0h7'";
    var before = jdbc.queryForObject(times, (rs, row) -> java.util.List.of(rs.getTimestamp(1).toInstant(), rs.getTimestamp(2).toInstant()));
    ObjectNode update = next("USER_UPDATED");
    ((ObjectNode) update.get("user")).put("city", "New York");
    ((ObjectNode) update.get("user").get("iPassRoles").get(0)).put("displayName", "Updated KYC Analyst");
    assertThat(post(update).status()).isEqualTo(200);
    var after = jdbc.queryForObject(times, (rs, row) -> java.util.List.of(rs.getTimestamp(1).toInstant(), rs.getTimestamp(2).toInstant()));
    for (int j = 0; j < 2; j++) {
      assertThat(after.get(j)).isAfter(before.get(j));
    }
    assertThat(post(termination()).status()).isEqualTo(200);
    assertThat(jdbc.queryForObject("SELECT updated_at FROM pharos_uam.employee", java.sql.Timestamp.class).toInstant()).isAfter(after.get(0));
  }

  @Test
  void contractorWithoutEmailAndSeparateManagerNamesArePersisted() throws Exception {
    ObjectNode user = (ObjectNode) initial.get("user");
    user.put("sourceSystem", "VNDLY").put("employeeClass", "Contractor").put("employeeClass", "Contractor").putNull("email");
    ((ObjectNode) user.get("manager")).put("lastName", "van der Patel").putNull("middleName");
    assertThat(post(initial).status()).isEqualTo(200);
    assertThat(jdbc.queryForObject("SELECT email FROM pharos_uam.employee", String.class)).isNull();
    assertThat(jdbc.queryForObject("SELECT manager_last_name FROM pharos_uam.employee", String.class)).isEqualTo("van der Patel");
    assertThat(jdbc.queryForObject("SELECT manager_middle_name FROM pharos_uam.employee", String.class)).isNull();
    ObjectNode update = next("USER_UPDATED");
    ((ObjectNode) update.get("user")).remove("email");
    assertThat(post(update).status()).isEqualTo(200);
    assertThat(jdbc.queryForObject("SELECT email FROM pharos_uam.employee", String.class)).isNull();
  }

  @Test
  void employeesShareRoleDefinitionsButKeepIndependentAssignments() throws Exception {
    assertThat(post(initial).status()).isEqualTo(200);
    ObjectNode other = next("USER_PROVISIONED");
    ((ObjectNode) other.get("user")).put("employeeId", "OTHER").put("oktaAccountId", "00u-other");
    assertThat(post(other).status()).isEqualTo(200);
    ObjectNode remove = next("USER_UPDATED");
    ((ObjectNode) remove.get("user")).putArray("iPassRoles");
    assertThat(post(remove).status()).isEqualTo(200);
    assertThat(active()).isEqualTo(3);
    assertThat(jdbc.queryForObject("SELECT count(*) FROM pharos_uam.ipass_role", Long.class)).isEqualTo(3);
    assertThat(jdbc.queryForObject("SELECT count(*) FROM pharos_uam.employee_role_assignment WHERE employee_id='OTHER' AND removal_observed_at IS "
        + "NULL", Long.class))
      .isEqualTo(3);
  }

  @Test
  void jobDetailsArePersistedAndNullClearsPreviousValues() throws Exception {
    assertThat(post(initial).status()).isEqualTo(200);
    assertThat(jdbc.queryForObject("SELECT job_code FROM pharos_uam.employee", String.class)).isEqualTo("2726T");
    ObjectNode update = next("USER_UPDATED");
    ((ObjectNode) update.get("user").get("jobDetails")).putNull("jobCode").put("department", "Global Investigations");
    assertThat(post(update).status()).isEqualTo(200);
    assertThat(jdbc.queryForObject("SELECT job_code FROM pharos_uam.employee", String.class)).isNull();
    assertThat(jdbc.queryForObject("SELECT department FROM pharos_uam.employee", String.class)).isEqualTo("Global Investigations");
  }

  @Test
  void supplierIsPersistedAndMissingValueClearsIt() throws Exception {
    ((ObjectNode) initial.get("user"))
      .put("sourceSystem", "VNDLY")
      .put("employeeClass", "Contractor")
      .put("supplier", "Example Technology Services");
    assertThat(post(initial).status()).isEqualTo(200);
    assertThat(jdbc.queryForObject("SELECT supplier FROM pharos_uam.employee", String.class)).isEqualTo("Example Technology Services");
    ObjectNode update = next("USER_UPDATED");
    ((ObjectNode) update.get("user")).remove("supplier");
    assertThat(post(update).status()).isEqualTo(200);
    assertThat(jdbc.queryForObject("SELECT supplier FROM pharos_uam.employee", String.class)).isNull();
  }

  @Test
  void terminationBeforeProvisioningAllowsMissingOktaId() throws Exception {
    assertThat(post(termination()).status()).isEqualTo(200);
    assertThat(jdbc.queryForObject("SELECT okta_account_id FROM pharos_uam.employee", String.class)).isNull();
    assertThat(jdbc.queryForObject("SELECT employment_status FROM pharos_uam.employee", String.class)).isEqualTo("TERMINATED");
  }

  @Test
  void concurrentEmployeesShareOneRoleCatalog() throws Exception {
    ObjectNode other = next("USER_PROVISIONED");
    ((ObjectNode) other.get("user")).put("employeeId", "OTHER").put("oktaAccountId", "00u-other");
    var start = new java.util.concurrent.CountDownLatch(1);
    try (var executor = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
      var first = executor.submit(() -> {
        start.await();
        return post(initial);
      });
      var second = executor.submit(() -> {
        start.await();
        return post(other);
      });
      start.countDown();
      assertThat(first.get(15, java.util.concurrent.TimeUnit.SECONDS).status()).isEqualTo(200);
      assertThat(second.get(15, java.util.concurrent.TimeUnit.SECONDS).status()).isEqualTo(200);
    }
    assertThat(active()).isEqualTo(6);
    assertThat(jdbc.queryForObject("SELECT count(*) FROM pharos_uam.ipass_role", Long.class)).isEqualTo(3);
  }

  @Test
  void concurrentEmployeesCannotClaimTheSameOktaId() throws Exception {
    ObjectNode other = next("USER_PROVISIONED");
    ((ObjectNode) other.get("user")).put("employeeId", "OTHER");
    var start = new java.util.concurrent.CountDownLatch(1);
    try (var executor = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
      var first = executor.submit(() -> {
        start.await();
        return post(initial);
      });
      var second = executor.submit(() -> {
        start.await();
        return post(other);
      });
      start.countDown();
      assertThat(List.of(first.get(15, java.util.concurrent.TimeUnit.SECONDS).status(),
          second.get(15, java.util.concurrent.TimeUnit.SECONDS).status()))
        .containsExactlyInAnyOrder(200, 400);
    }
    assertThat(jdbc.queryForObject("SELECT count(*) FROM pharos_uam.employee", Long.class)).isEqualTo(1);
    assertThat(active()).isEqualTo(3);
  }

  @Test
  void unchangedSnapshotsPreserveTimestampsAndEventRetriesPreserveReceiptTime() throws Exception {
    assertThat(post(initial).status()).isEqualTo(200);
    String query =
        "SELECT e.created_at AS employee_created,e.updated_at AS employee_updated,r.created_at AS role_created,r.updated_at AS role_updated FROM pharos_uam.employee e "
        + "CROSS JOIN pharos_uam.ipass_role r WHERE r.entitlement_value='00g8n4q2r6T9vWxYz0h7'";
    var before = jdbc.queryForMap(query);
    UUID eventId = UUID.fromString(initial.get("eventId").asString());
    var receivedAt =
        jdbc.queryForObject("SELECT received_at FROM pharos_uam.ipass_event WHERE event_id=?", java.sql.Timestamp.class, eventId);
    assertThat(post(next("USER_UPDATED")).status()).isEqualTo(200);
    assertThat(jdbc.queryForMap(query)).isEqualTo(before);
    assertThat(post(initial).status()).isEqualTo(200);
    assertThat(jdbc.queryForMap(query)).isEqualTo(before);
    assertThat(jdbc.queryForObject("SELECT received_at FROM pharos_uam.ipass_event WHERE event_id=?", java.sql.Timestamp.class, eventId))
      .isEqualTo(receivedAt);
  }

  @Test
  void snapshotAuditPreservesObservationPeriodsAndOriginalPayloads() throws Exception {
    java.time.Instant started = java.time.Instant.now().minusMillis(1);
    assertThat(post(initial).status()).isEqualTo(200);
    UUID originalId = UUID.fromString(initial.get("eventId").asString());
    String entitlement = initial.get("user").get("iPassRoles").get(0).get("entitlementValue").asString();
    String periodSql =
        "SELECT a.first_observed_at,a.assignment_event_id FROM pharos_uam.employee_role_assignment a "
        + "JOIN pharos_uam.ipass_role r ON r.role_id=a.role_id WHERE r.entitlement_value=?";
    var originalPeriod = jdbc.queryForMap(periodSql, entitlement);
    java.time.Instant firstObserved = ((java.sql.Timestamp) originalPeriod.get("first_observed_at")).toInstant();
    assertThat(firstObserved).isAfterOrEqualTo(started).isBeforeOrEqualTo(java.time.Instant.now());
    assertThat(originalPeriod.get("assignment_event_id")).isEqualTo(originalId);
    assertThat(jdbc.queryForObject("SELECT count(DISTINCT first_observed_at) FROM pharos_uam.employee_role_assignment", Long.class))
      .isEqualTo(1);

    ObjectNode update = next("USER_UPDATED");
    ((ArrayNode) update.get("user").get("iPassRoles")).remove(1);
    ((ObjectNode) update.get("user").get("iPassRoles").get(0)).put("roleDescription", "Revised role description");
    assertThat(post(update).status()).isEqualTo(200);
    assertThat(jdbc.queryForMap(periodSql, entitlement)).isEqualTo(originalPeriod);
    UUID removalId = UUID.fromString(update.get("eventId").asString());
    assertThat(jdbc.queryForObject("SELECT removal_event_id FROM pharos_uam.employee_role_assignment WHERE removal_observed_at IS NOT NULL",
        UUID.class))
      .isEqualTo(removalId);
    var removed = jdbc.queryForObject("SELECT removal_observed_at FROM pharos_uam.employee_role_assignment WHERE removal_observed_at IS "
        + "NOT NULL", java.sql.Timestamp.class);
    assertThat(removed.toInstant()).isAfterOrEqualTo(firstObserved);

    var audit = http.send(HttpRequest
          .newBuilder(URI.create("http://localhost:" + port + "/api/v1/ipass/events/" + originalId))
          .GET()
          .build(), HttpResponse.BodyHandlers.ofString());
    assertThat(audit.statusCode()).isEqualTo(200);
    assertThat(mapper.readTree(audit.body()).get("payload")).isEqualTo(initial);
    ObjectNode conflict = initial.deepCopy();
    ((ObjectNode) conflict.get("user")).put("city", "Changed on conflicting retry");
    assertThat(post(conflict).status()).isEqualTo(400);
    assertThat(mapper.readTree(jdbc.queryForObject("SELECT payload::text FROM pharos_uam.ipass_event WHERE event_id=?", String.class,
        originalId)))
      .isEqualTo(initial);
    assertThat(post(update).status()).isEqualTo(200);
    assertThat(jdbc.queryForObject("SELECT removal_observed_at FROM pharos_uam.employee_role_assignment WHERE removal_event_id=?",
        java.sql.Timestamp.class, removalId))
      .isEqualTo(removed);

    var history = http.send(HttpRequest
          .newBuilder(URI.create("http://localhost:" + port + "/api/v1/employees/WU100482?includeHistory=true"))
          .GET()
          .build(), HttpResponse.BodyHandlers.ofString());
    JsonNode periods = mapper.readTree(history.body()).get("assignments");
    assertThat(periods.size()).isEqualTo(3);
    for (JsonNode period : periods) {
      assertThat(period.get("assignmentEventId").asString()).isEqualTo(originalId.toString());
      assertThat(period.has("firstObservedAt")).isTrue();
      assertThat(java.time.Instant.parse(period.get("assignedAt").asString())).isEqualTo(java.time.Instant.parse("2026-07-11T14:00:00Z"));
      if (period.get("assignmentStatus").asString().equals("REMOVED")) {
        assertThat(period.get("removalEventId").asString()).isEqualTo(removalId.toString());
        assertThat(period.get("removalObservedAt").isNull()).isFalse();
      } else {
        assertThat(period.get("removalEventId").isNull()).isTrue();
      }
    }
  }

  @Test
  void sourceAssignmentDateCanBeEnrichedAndCorrectedWithoutLosingObservationHistory() throws Exception {
    ObjectNode firstRole = (ObjectNode) initial.get("user").get("iPassRoles").get(0);
    firstRole.remove("assignedAt");
    assertThat(post(initial).status()).isEqualTo(200);
    String periodSql =
        "SELECT a.assigned_at,a.first_observed_at,a.assignment_event_id FROM pharos_uam.employee_role_assignment a "
        + "JOIN pharos_uam.ipass_role r ON r.role_id=a.role_id WHERE r.entitlement_value=? AND a.removal_observed_at IS NULL";
    String entitlement = firstRole.get("entitlementValue").asString();
    var original = jdbc.queryForMap(periodSql, entitlement);
    assertThat(original.get("assigned_at")).isNull();
    ObjectNode enriched = next("USER_UPDATED");
    ((ObjectNode) enriched.get("user").get("iPassRoles").get(0)).put("assignedAt", "2026-07-11T14:00:00Z");
    assertThat(post(enriched).status()).isEqualTo(200);
    var known = jdbc.queryForMap(periodSql, entitlement);
    assertThat(((java.sql.Timestamp) known.get("assigned_at")).toInstant()).isEqualTo(java.time.Instant.parse("2026-07-11T14:00:00Z"));
    assertThat(known.get("first_observed_at")).isEqualTo(original.get("first_observed_at"));
    assertThat(known.get("assignment_event_id")).isEqualTo(original.get("assignment_event_id"));
    ObjectNode missing = next("USER_UPDATED");
    assertThat(post(missing).status()).isEqualTo(200);
    assertThat(jdbc.queryForMap(periodSql, entitlement)).isEqualTo(known);
    ObjectNode nulled = next("USER_UPDATED");
    ((ObjectNode) nulled.get("user").get("iPassRoles").get(0)).putNull("assignedAt");
    assertThat(post(nulled).status()).isEqualTo(200);
    assertThat(jdbc.queryForMap(periodSql, entitlement)).isEqualTo(known);
    ObjectNode correction = next("USER_UPDATED");
    ((ObjectNode) correction.get("user").get("iPassRoles").get(0)).put("assignedAt", "2026-07-10T10:00:00Z");
    assertThat(post(correction).status()).isEqualTo(200);
    var corrected = jdbc.queryForMap(periodSql, entitlement);
    assertThat(((java.sql.Timestamp) corrected.get("assigned_at")).toInstant()).isEqualTo(java.time.Instant.parse("2026-07-10T10:00:00Z"));
    assertThat(corrected.get("first_observed_at")).isEqualTo(original.get("first_observed_at"));
    assertThat(corrected.get("assignment_event_id")).isEqualTo(original.get("assignment_event_id"));
    JsonNode audit = mapper.readTree(jdbc.queryForObject("SELECT payload::text FROM pharos_uam.ipass_event WHERE event_id=?", String.class,
        UUID.fromString(enriched.get("eventId").asString())));
    assertThat(audit.get("user").get("iPassRoles").get(0).get("assignedAt").asString()).isEqualTo("2026-07-11T14:00:00Z");
    assertThat(jdbc.queryForObject("SELECT count(*) FROM pharos_uam.employee_role_assignment", Long.class)).isEqualTo(3);
    ObjectNode removeAll = next("USER_UPDATED");
    ((ObjectNode) removeAll.get("user")).putArray("iPassRoles");
    assertThat(post(removeAll).status()).isEqualTo(200);
    assertThat(post(next("USER_UPDATED")).status()).isEqualTo(200);
    assertThat(jdbc.queryForMap(periodSql, entitlement).get("assigned_at")).isNull();
    assertThat(jdbc.queryForObject("SELECT count(*) FROM pharos_uam.employee_role_assignment", Long.class)).isEqualTo(6);
  }
}
