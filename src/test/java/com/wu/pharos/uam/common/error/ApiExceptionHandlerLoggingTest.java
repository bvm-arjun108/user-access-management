package com.wu.pharos.uam.common.error;

import static org.assertj.core.api.Assertions.*;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.sql.SQLException;
import org.junit.jupiter.api.*;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataAccessResourceFailureException;

class ApiExceptionHandlerLoggingTest {
  final Logger logger = (Logger) LoggerFactory.getLogger(ApiExceptionHandler.class);
  final ListAppender<ILoggingEvent> logs = new ListAppender<>();

  @BeforeEach
  void setup() {
    MDC.put("correlationId", "test-correlation");
    logs.start();
    logger.addAppender(logs);
  }

  @AfterEach
  void cleanup() {
    logger.detachAppender(logs);
    logs.stop();
    MDC.clear();
  }

  @Test
  void databaseErrorIncludesDiagnosticFramesAndSqlStateWithoutData() {
    var cause = new SQLException("employee-private-value", "08006");
    var response = new ApiExceptionHandler().database(new DataAccessResourceFailureException("private-sql-statement", cause));
    assertThat(response.getStatusCode().value()).isEqualTo(500);
    var event = logs.list.getFirst();
    assertThat(event.getLevel()).isEqualTo(Level.ERROR);
    assertThat(event.getThrowableProxy().getMessage())
      .contains("java.sql.SQLException", "sqlState=08006")
      .doesNotContain("employee-private-value", "private-sql-statement");
    assertThat(event.getThrowableProxy().getStackTraceElementProxyArray()).isNotEmpty();
  }

  @Test
  void unexpectedErrorHasStackFramesAndNoSensitiveExceptionMessage() {
    var response = new ApiExceptionHandler().unexpected(new IllegalStateException("private-payload"));
    assertThat(response.getBody().correlationId()).isEqualTo("test-correlation");
    assertThat(logs.list.getFirst().getThrowableProxy().getMessage())
      .contains("java.lang.IllegalStateException")
      .doesNotContain("private-payload");
    assertThat(logs.list.getFirst().getThrowableProxy().getStackTraceElementProxyArray()).isNotEmpty();
  }
}
