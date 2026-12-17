package com.wu.pharos.uam.common.web;

import static org.assertj.core.api.Assertions.*;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import jakarta.servlet.ServletException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class CorrelationIdFilterTest {
  final CorrelationIdFilter filter = new CorrelationIdFilter();
  final Logger logger = (Logger) LoggerFactory.getLogger(CorrelationIdFilter.class);
  final ListAppender<ILoggingEvent> logs = new ListAppender<>() {
    @Override
    protected void append(ILoggingEvent event) {
      event.prepareForDeferredProcessing();
      super.append(event);
    }
  };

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
  }

  @ParameterizedTest
  @ValueSource(ints = {200, 400, 401, 403, 404, 500})
  void logsEveryApiOutcomeWithTheResponseCorrelationId(int status) throws Exception {
    var request = new MockHttpServletRequest("GET", "/api/v1/accounts");
    request.addHeader("x-api-key", "do-not-log-me");
    request.addHeader(CorrelationIdFilter.HEADER, "untrusted-caller-id");
    request.setQueryString("secret=do-not-log-query");
    var response = new MockHttpServletResponse();
    filter.doFilter(request, response, (req, res) -> {
      assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).isEqualTo(response.getHeader(CorrelationIdFilter.HEADER));
      assertThat(MDC.get("httpMethod")).isEqualTo("GET");
      MDC.put(CorrelationIdFilter.CALLER_KEY, "ipass-service");
      response.setStatus(status);
    });
    String id = response.getHeader(CorrelationIdFilter.HEADER);
    assertThatCode(() -> UUID.fromString(id)).doesNotThrowAnyException();
    assertThat(id).isNotEqualTo("untrusted-caller-id");
    assertThat(logs.list).hasSize(2);
    assertThat(logs.list).allSatisfy(event -> {
      assertThat(event.getMDCPropertyMap()).containsEntry("correlationId", id).containsEntry("httpMethod", "GET");
      assertThat(event.getFormattedMessage()).doesNotContain("do-not-log", "Bearer", "secret=");
    });
    var completion = logs.list.getLast();
    assertThat(completion.getFormattedMessage()).contains("status=" + status, "durationMs=", "path=/api/v1/accounts");
    assertThat(completion.getMDCPropertyMap()).containsEntry("caller", "ipass-service");
    assertThat(completion.getLevel()).isEqualTo(status >= 500 ? Level.ERROR : status >= 400 ? Level.WARN : Level.INFO);
    assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
  }

  @Test
  void restoresEnclosingMdcEvenWhenARequestThrows() {
    Map<String, String> previous = Map.of("correlationId", "parent", "caller", "parent-caller", "other", "retained");
    MDC.setContextMap(previous);
    var response = new MockHttpServletResponse();
    assertThatThrownBy(() -> filter.doFilter(new MockHttpServletRequest("GET", "/api/v1/accounts"), response, (req, res) -> {
      throw new ServletException("private-details");
    }))
      .isInstanceOf(ServletException.class);
    assertThat(logs.list.getLast().getFormattedMessage()).contains("status=500").doesNotContain("private-details");
    assertThat(MDC.getCopyOfContextMap()).isEqualTo(previous);
  }

  @Test
  void reusedWorkerThreadGetsFreshIdsAndNoLeakedContext() throws Exception {
    try (var executor = Executors.newSingleThreadExecutor()) {
      String first = executor.submit(this::requestOnWorker).get();
      String second = executor.submit(this::requestOnWorker).get();
      assertThat(first).isNotEqualTo(second);
      assertThat(executor.submit(MDC::getCopyOfContextMap).get()).isNullOrEmpty();
    }
  }

  @Test
  void callerIsUnattributedWithoutAServerPrincipalAndIdentityHeadersAreNotTrusted() throws Exception {
    var request = new MockHttpServletRequest("GET", "/api/v1/accounts");
    request.addHeader("x-api-key", "private-key");
    request.addHeader("Authorization", "Bearer private-token");
    request.addHeader("X-Caller", "forged-caller");
    request.addHeader("X-Authenticated-User", "forged-user");
    filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> {
      assertThat(MDC.get(CorrelationIdFilter.CALLER_KEY)).isEqualTo("unattributed");
    });
    assertThat(logs.list).allSatisfy(event -> {
      assertThat(event.getMDCPropertyMap()).containsEntry("caller", "unattributed");
      assertThat(event.getFormattedMessage()).doesNotContain("private-key", "private-token", "forged-caller", "forged-user");
    });
    assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
  }

  @Test
  void serverEstablishedPrincipalCanSupplyCallerContextWithoutCredentialValidation() throws Exception {
    var request = new MockHttpServletRequest("GET", "/api/v1/accounts");
    request.setUserPrincipal(() -> "ipass-service");
    filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> {
      assertThat(MDC.get(CorrelationIdFilter.CALLER_KEY)).isEqualTo("ipass-service");
    });
    assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
  }

  private String requestOnWorker() throws Exception {
    assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
    var response = new MockHttpServletResponse();
    filter.doFilter(new MockHttpServletRequest("GET", "/api/v1/accounts"), response, (req, res) -> {});
    return response.getHeader(CorrelationIdFilter.HEADER);
  }

  @Test
  void controlCharactersCannotCreateExtraLogLines() throws Exception {
    filter.doFilter(new MockHttpServletRequest("GET", "/api/v1/\r\nforged\tentry"), new MockHttpServletResponse(), (req, res) -> {});
    assertThat(logs.list).allSatisfy(event -> assertThat(event.getFormattedMessage()).doesNotContain("\r", "\n", "\t"));
  }
}
