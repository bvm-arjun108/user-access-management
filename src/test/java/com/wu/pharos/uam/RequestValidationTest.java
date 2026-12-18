package com.wu.pharos.uam;

import static org.assertj.core.api.Assertions.*;
import com.wu.pharos.uam.account.dto.*;
import com.wu.pharos.uam.common.web.RequestParameters;
import jakarta.validation.*;
import java.util.List;
import org.junit.jupiter.api.*;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

class RequestValidationTest {
  final JsonMapper json = JsonMapper.builder().findAndAddModules().enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();
  static ValidatorFactory factory;
  static Validator validator;
  ObjectNode initial;

  @BeforeAll
  static void validators() {
    factory = Validation.buildDefaultValidatorFactory();
    validator = factory.getValidator();
  }

  @AfterAll
  static void close() {
    factory.close();
  }

  @BeforeEach
  void fixture() throws Exception {
    initial = (ObjectNode) json.readTree(getClass().getResourceAsStream("/create-account.json"));
  }

  @Test
  void validEmployeeAndRolePayloadPassBeanValidation() {
    assertThat(validator.validate(json.treeToValue(initial, CreateAccountRequest.class))).isEmpty();
  }

  @Test
  void invalidEmploymentAndEmptyInitialRoleArrayAreRejected() {
    initial.put("employmentStatus", "TERMINATED");
    initial.putArray("iPassRoles");
    assertThat(validator.validate(json.treeToValue(initial, CreateAccountRequest.class)))
      .extracting(v -> v.getPropertyPath().toString())
      .contains("employmentStatus", "iPassRoles");
  }

  @Test
  void incompleteRoleDefinitionIsRejected() {
    ((ObjectNode) initial.get("iPassRoles").get(0)).remove("displayName");
    assertThatThrownBy(() -> json.treeToValue(initial, CreateAccountRequest.class)).hasMessageContaining("displayName");
  }

  @Test
  void profileReplacementRequiresNullableFieldsToo() {
    initial.remove(List.of("employeeId", "oktaAccountId", "iPassRoles"));
    initial.remove("supplier");
    assertThatThrownBy(() -> json.treeToValue(initial, UpdateAccountRequest.class)).hasMessageContaining("supplier");
  }

  @Test
  void identityAndAccessFieldsCannotBeIncludedInProfileReplacement() {
    initial.remove(List.of("employeeId", "oktaAccountId", "iPassRoles"));
    initial.put("userProfileStatus", "ENABLED");
    assertThatThrownBy(() -> json.treeToValue(initial, UpdateAccountRequest.class)).hasMessageContaining("userProfileStatus");
  }

  @Test
  void statusInstructionsAndIdentifiersUseAgreedValues() {
    assertThat(validator.validate(new StatusRequest("ENABLED", null))).isEmpty();
    assertThat(validator.validate(new StatusRequest("enable", null))).isNotEmpty();
    assertThatCode(() -> RequestParameters.entitlementValue("00gh35t89786thgf")).doesNotThrowAnyException();
    assertThatThrownBy(() -> RequestParameters.entitlementValue("KYC_ANALYST_QA")).isInstanceOf(RuntimeException.class);
    assertThatThrownBy(() -> RequestParameters.employeeId(" WU100482")).isInstanceOf(RuntimeException.class);
    assertThatThrownBy(() -> RequestParameters.page(0, 501)).isInstanceOf(RuntimeException.class);
  }
}
