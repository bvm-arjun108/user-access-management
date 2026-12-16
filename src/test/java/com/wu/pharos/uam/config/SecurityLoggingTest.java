package com.wu.pharos.uam.config;

import static org.assertj.core.api.Assertions.*;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.wu.pharos.uam.common.web.CorrelationIdFilter;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.*;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.context.annotation.*;
import org.springframework.mock.web.*;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

class SecurityLoggingTest {
  static final String INTEGRATION = "mock-integration-token-only-for-unit-tests";
  static final String AUDIT = "mock-audit-read-token-only-for-unit-tests";
  static AnnotationConfigWebApplicationContext context;
  static Filter security;
  final Logger logger = (Logger) LoggerFactory.getLogger(SecurityConfiguration.class);
  final ListAppender<ILoggingEvent> logs = new ListAppender<>() {
    @Override
    protected void append(ILoggingEvent event) {
      event.prepareForDeferredProcessing();
      super.append(event);
    }
  };

  @Configuration
  @EnableWebSecurity
  @Import(SecurityConfiguration.class)
  static class TestConfiguration {
    @Bean
    ObjectMapper mapper() {
      return JsonMapper.builder().findAndAddModules().build();
    }
  }

  @BeforeAll
  static void securityOnly() {
    // Only security configuration and mock servlet requests: no Boot application, JPA or database.
    context = new AnnotationConfigWebApplicationContext();
    context.setServletContext(new MockServletContext());
    context
      .getEnvironment()
      .getPropertySources()
      .addFirst(
          new org.springframework.core.env.MapPropertySource("unit-test",
              java.util.Map.of("uam.security.integration-token", INTEGRATION, "uam.security.audit-token", AUDIT)));
    context.register(TestConfiguration.class);
    context.refresh();
    security = context.getBean("springSecurityFilterChain", Filter.class);
  }

  @AfterAll
  static void close() {
    context.close();
  }

  @BeforeEach
  void setup() {
    MDC.clear();
    logs.start();
    logger.addAppender(logs);
  }

  @AfterEach
  void cleanup() {
    logger.detachAppender(logs);
    logs.stop();
    MDC.clear();
    SecurityContextHolder.clearContext();
  }

  @Test
  void missingAuthorizationReturns401AndLogsTheReasonWithCorrelation() throws Exception {
    var response = call("/api/v1/accounts", null);
    assertThat(response.getStatus()).isEqualTo(401);
    assertThat(response.getHeader("WWW-Authenticate")).isEqualTo("Bearer");
    assertThat(response.getContentAsString()).contains(response.getHeader(CorrelationIdFilter.HEADER), "UNAUTHORIZED");
    assertLog(response, "missing_authorization_header", "anonymous");
  }

  @Test
  void invalidBearerIsNotLogged() throws Exception {
    var response = call("/api/v1/accounts", "private-invalid-credential");
    assertThat(response.getStatus()).isEqualTo(401);
    assertLog(response, "invalid_bearer_credentials", "anonymous");
  }

  @Test
  void integrationCredentialCannotReadInternalAudit() throws Exception {
    var response = call("/api/v1/audit-events", INTEGRATION);
    assertThat(response.getStatus()).isEqualTo(403);
    assertLog(response, "insufficient_authority", "ipass-service");
  }

  @Test
  void correctCredentialsReachTheHandlerAndLeaveNoMdc() throws Exception {
    assertThat(call("/api/v1/accounts", INTEGRATION).getStatus()).isEqualTo(200);
    assertThat(call("/api/v1/audit-events", AUDIT).getStatus()).isEqualTo(200);
    assertThat(logs.list).isEmpty();
    assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
  }

  private MockHttpServletResponse call(String path, String token) throws Exception {
    var request = new MockHttpServletRequest("GET", path);
    request.setServletPath(path);
    if (token != null) {
      request.addHeader("Authorization", "Bearer " + token);
    }
    var response = new MockHttpServletResponse();
    new CorrelationIdFilter().doFilter(request, response, (req, res) -> security.doFilter(req, res, (r, s) -> {
      assertThat(MDC.get(CorrelationIdFilter.CALLER_KEY)).isEqualTo(SecurityContextHolder.getContext().getAuthentication().getName());
      response.setStatus(200);
    }));
    return response;
  }

  private void assertLog(MockHttpServletResponse response, String reason, String caller) {
    assertThat(logs.list).hasSize(1);
    var event = logs.list.getFirst();
    assertThat(event.getFormattedMessage()).contains(reason).doesNotContain(INTEGRATION, AUDIT, "private-invalid-credential");
    assertThat(event.getMDCPropertyMap())
      .containsEntry("correlationId", response.getHeader(CorrelationIdFilter.HEADER))
      .containsEntry("caller", caller);
  }
}
