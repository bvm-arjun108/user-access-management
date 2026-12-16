package com.wu.pharos.uam.config;

import static org.assertj.core.api.Assertions.*;
import com.wu.pharos.uam.common.web.CorrelationIdFilter;
import jakarta.servlet.Filter;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.*;
import org.slf4j.MDC;
import org.springframework.core.env.MapPropertySource;
import org.springframework.mock.web.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;

class LocalSecurityTest {
  @AfterEach
  void cleanup() {
    MDC.clear();
    SecurityContextHolder.clearContext();
  }

  @Test
  void disabledSecurityAllowsProvisioningAndAuditWithoutTokens() throws Exception {
    try (var context = context(false)) {
      var security = context.getBean("springSecurityFilterChain", Filter.class);
      for (String method : new String[] {"GET", "POST", "PUT", "DELETE"}) {
        assertThat(call(security, method, "/api/v1/accounts", "local-test").getStatus()).isEqualTo(200);
      }
      assertThat(call(security, "GET", "/api/v1/audit-events", "local-test").getStatus()).isEqualTo(200);
      assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
      assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }
  }

  @Test
  void enabledSecurityStillRejectsMissingCredentials() throws Exception {
    try (var context = context(true)) {
      assertThat(call(context.getBean("springSecurityFilterChain", Filter.class), "GET", "/api/v1/accounts", null).getStatus()).isEqualTo(
          401);
    }
  }

  @Test
  void missingFlagDefaultsToEnabled() throws Exception {
    try (var context = context(null)) {
      assertThat(call(context.getBean("springSecurityFilterChain", Filter.class), "GET", "/api/v1/accounts", null).getStatus()).isEqualTo(
          401);
    }
  }

  private AnnotationConfigWebApplicationContext context(Boolean enabled) {
    var context = new AnnotationConfigWebApplicationContext();
    context.setServletContext(new MockServletContext());
    Map<String, Object> properties = new HashMap<>(Map.of("uam.security.integration-token", SecurityLoggingTest.INTEGRATION,
        "uam.security.audit-token", SecurityLoggingTest.AUDIT));
    if (enabled != null) {
      properties.put("spring.security.enabled", enabled.toString());
    }
    context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("unit-test", properties));
    context.register(SecurityLoggingTest.TestConfiguration.class);
    context.refresh();
    return context;
  }

  private MockHttpServletResponse call(Filter security, String method, String path, String caller) throws Exception {
    var request = new MockHttpServletRequest(method, path);
    request.setServletPath(path);
    var response = new MockHttpServletResponse();
    new CorrelationIdFilter().doFilter(request, response, (req, res) -> security.doFilter(req, res, (r, s) -> {
      assertThat(SecurityContextHolder.getContext().getAuthentication().getName()).isEqualTo(caller);
      assertThat(MDC.get(CorrelationIdFilter.CALLER_KEY)).isEqualTo(caller);
      assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).isEqualTo(response.getHeader(CorrelationIdFilter.HEADER));
      response.setStatus(200);
    }));
    return response;
  }
}
