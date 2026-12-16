package com.wu.pharos.uam.config;

import com.wu.pharos.uam.common.error.ApiError;
import com.wu.pharos.uam.common.web.CorrelationIdFilter;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Arrays;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

@Configuration
@EnableConfigurationProperties(SecurityProperties.class)
public class SecurityConfiguration {
  private static final Logger LOG = LoggerFactory.getLogger(SecurityConfiguration.class);

  @Bean
  SecurityFilterChain apiSecurity(HttpSecurity http, SecurityProperties properties, ObjectMapper mapper,
      @Value("${spring.security.enabled:true}") boolean securityEnabled) throws Exception {
    if (!securityEnabled) {
      LOG.info("Local testing: API authentication is disabled; requests are recorded as local-test");
    }
    return http
      // These APIs authenticate with bearer headers, never ambient browser cookies.
      .csrf(csrf -> csrf.disable())
      .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
      .requestCache(c -> c.disable())
      .formLogin(f -> f.disable())
      .httpBasic(b -> b.disable())
      .logout(l -> l.disable())
      .authorizeHttpRequests(a -> a
        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**", "/openapi/**", "/actuator/health", "/error")
        .permitAll()
        .requestMatchers(HttpMethod.GET, "/api/v1/audit-events")
        .hasAuthority("AUDIT_READ")
        .requestMatchers("/api/v1/audit-events", "/api/v1/audit-events/**")
        .denyAll()
        .requestMatchers("/api/v1/**")
        .hasAuthority("INTEGRATION")
        .anyRequest()
        .denyAll())
      .exceptionHandling(e -> e
        .authenticationEntryPoint((request, response, exception) -> {
          String reason = request.getHeader("Authorization") == null ? "missing_authorization_header" : "invalid_bearer_credentials";
          LOG.warn("Authentication rejected reason={}", reason);
          error(response, mapper, 401, "UNAUTHORIZED", "Authentication is missing or invalid.");
        })
        .accessDeniedHandler((request, response, exception) -> {
          LOG.warn("Authorization rejected reason=insufficient_authority");
          error(response, mapper, 403, "FORBIDDEN", "The caller is not authorized for this operation.");
        }))
      .addFilterBefore(securityEnabled ? new TokenFilter(properties) : new LocalTestingFilter(), AnonymousAuthenticationFilter.class)
      .build();
  }

  private static void error(HttpServletResponse response, ObjectMapper mapper, int status, String code, String message) throws IOException {
    response.setStatus(status);
    response.setContentType("application/json");
    if (status == 401) {
      response.setHeader("WWW-Authenticate", "Bearer");
    }
    response
      .getWriter()
      .write(mapper.writeValueAsString(new ApiError(Instant.now(), status, code, message, MDC.get(CorrelationIdFilter.MDC_KEY))));
  }

  private static void authenticate(String caller, String... authorities) {
    var context = SecurityContextHolder.createEmptyContext();
    context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(caller, null,
        Arrays.stream(authorities).map(SimpleGrantedAuthority::new).toList()));
    SecurityContextHolder.setContext(context);
    MDC.put(CorrelationIdFilter.CALLER_KEY, caller);
  }

  private static final class LocalTestingFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws IOException, ServletException {
      authenticate("local-test", "INTEGRATION", "AUDIT_READ");
      chain.doFilter(request, response);
    }
  }

  private static final class TokenFilter extends OncePerRequestFilter {
    private final byte[] integration;
    private final byte[] audit;

    TokenFilter(SecurityProperties p) {
      integration = p.integrationToken().getBytes(StandardCharsets.UTF_8);
      audit = p.auditToken().getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws IOException, ServletException {
      String header = request.getHeader("Authorization");
      if (header != null && header.regionMatches(true, 0, "Bearer ", 0, 7)) {
        byte[] candidate = header.substring(7).getBytes(StandardCharsets.UTF_8);
        boolean isIntegration = MessageDigest.isEqual(integration, candidate);
        boolean isAudit = MessageDigest.isEqual(audit, candidate);
        if (isIntegration || isAudit) {
          authenticate(isIntegration ? "ipass-service" : "pharos-audit", isIntegration ? "INTEGRATION" : "AUDIT_READ");
        }
      }
      chain.doFilter(request, response);
    }
  }
}
