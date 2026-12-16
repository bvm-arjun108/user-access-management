package com.wu.pharos.uam.common.error;

import com.wu.pharos.uam.common.web.CorrelationIdFilter;
import java.time.Instant;
import java.util.Comparator;
import org.slf4j.*;
import org.springframework.dao.*;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class ApiExceptionHandler {
  private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);

  @ExceptionHandler(ApiException.class)
  ResponseEntity<ApiError> domain(ApiException e) {
    return response(e.status(), e.code(), e.getMessage());
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<ApiError> validation(MethodArgumentNotValidException e) {
    String message = e
      .getBindingResult()
      .getFieldErrors()
      .stream()
      .sorted(Comparator.comparing(org.springframework.validation.FieldError::getField))
      .map(f -> f.getField() + ": " + f.getDefaultMessage())
      .findFirst()
      .orElse("Invalid request body.");
    return response(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", message);
  }

  @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
  ResponseEntity<ApiError> malformed(Exception e) {
    return response(HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
        "Invalid JSON or parameter type. Include all required fields and valid timestamps with a timezone.");
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  ResponseEntity<ApiError> conflict(DataIntegrityViolationException e) {
    // Only a uniqueness collision is a client conflict; an audit/FK failure is a server failure.
    if (!(e.getMostSpecificCause() instanceof java.sql.SQLException sql) || !"23505".equals(sql.getSQLState())) {
      return database(e);
    }
    return response(HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
        "Request conflicts with an existing identity or violates a data constraint. No changes were saved.");
  }

  @ExceptionHandler(DataAccessException.class)
  ResponseEntity<ApiError> database(Exception e) {
    logFailure("Database request failed", e);
    return response(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_SERVER_ERROR",
        "Database operation could not be completed. Use the correlation ID when reporting this failure.");
  }

  @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
  ResponseEntity<ApiError> missing(Exception e) {
    return response(HttpStatus.NOT_FOUND, "NOT_FOUND", "Resource not found.");
  }

  @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
  ResponseEntity<ApiError> method(Exception e) {
    return response(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED", "HTTP method is not supported for this resource.");
  }

  @ExceptionHandler(org.springframework.web.HttpMediaTypeNotSupportedException.class)
  ResponseEntity<ApiError> media(Exception e) {
    return response(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE", "Use Content-Type: application/json.");
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<ApiError> unexpected(Exception e) {
    logFailure("Unhandled request failure", e);
    return response(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_SERVER_ERROR",
        "Request could not be completed. Use the correlation ID when reporting this failure.");
  }

  private void logFailure(String message, Exception exception) {
    Throwable cause = exception;
    while (cause.getCause() != null && cause.getCause() != cause) {
      cause = cause.getCause();
    }
    String sqlState = cause instanceof java.sql.SQLException sql ? sql.getSQLState() : "n/a";
    // Preserve diagnostic frames without exception messages containing SQL values or employee data.
    var diagnostic =
        new RuntimeException(
            "type=" + exception.getClass().getName() + " rootCause=" + cause.getClass().getName() + " sqlState=" + sqlState);
    diagnostic.setStackTrace(cause.getStackTrace());
    LOG.error(message, diagnostic);
  }

  private ResponseEntity<ApiError> response(HttpStatus status, String code, String message) {
    String correlation = MDC.get(CorrelationIdFilter.MDC_KEY);
    // Never log employee payloads, bearer tokens, SQL parameters or exception messages.
    if (status.is4xxClientError()) {
      LOG.warn("Request rejected code={} status={}", code, status.value());
    }
    return ResponseEntity
      .status(status)
      .header("X-Correlation-ID", correlation)
      .body(new ApiError(Instant.now(), status.value(), code, message, correlation));
  }
}
