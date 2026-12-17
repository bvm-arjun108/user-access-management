package com.wu.pharos.uam.common.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter extends OncePerRequestFilter {
  public static final String HEADER = "X-Correlation-ID";
  public static final String MDC_KEY = "correlationId";
  public static final String CALLER_KEY = "caller";
  public static final String UNATTRIBUTED_CALLER = "unattributed";
  private static final Logger LOG = LoggerFactory.getLogger(CorrelationIdFilter.class);

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    Map<String, String> previous = MDC.getCopyOfContextMap();
    String correlationId = UUID.randomUUID().toString();
    long started = System.nanoTime();
    boolean failed = false;
    // Trace requests that reach Pharos; gateway authentication failures never enter this filter.
    response.setHeader(HEADER, correlationId);
    MDC.put(MDC_KEY, correlationId);
    MDC.put("httpMethod", request.getMethod());
    // A gateway identity mapping is not assumed. Never infer a caller from credentials or arbitrary headers.
    var principal = request.getUserPrincipal();
    String caller = principal == null ? null : principal.getName();
    MDC.put(CALLER_KEY, caller == null || caller.isBlank() ? UNATTRIBUTED_CALLER : caller.replaceAll("[\r\n\t]", "_"));
    // Exclude query strings and bodies; constrain user-controlled text to a single log line.
    String path = request.getRequestURI().replaceAll("[\r\n\t]", "_");
    path = path.substring(0, Math.min(path.length(), 256));
    boolean apiRequest = path.startsWith(request.getContextPath() + "/api/");
    try {
      if (apiRequest) {
        LOG.info("Request started path={}", path);
      }
      chain.doFilter(request, response);
    } catch (IOException | ServletException | RuntimeException | Error e) {
      failed = true;
      throw e;
    } finally {
      try {
        if (apiRequest) {
          int status = failed ? HttpServletResponse.SC_INTERNAL_SERVER_ERROR : response.getStatus();
          long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
          String message = "Request completed path={} status={} durationMs={}";
          if (status >= 500) {
            LOG.error(message, path, status, durationMs);
          } else if (status >= 400) {
            LOG.warn(message, path, status, durationMs);
          } else {
            LOG.info(message, path, status, durationMs);
          }
        }
      } finally {
        // Servlet threads may be reused; restore any enclosing context on every outcome.
        if (previous == null) {
          MDC.clear();
        } else {
          MDC.setContextMap(previous);
        }
      }
    }
  }
}
