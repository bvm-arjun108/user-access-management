package com.wu.pharos.uam.config;

import jakarta.validation.constraints.*;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("uam.security")
public record SecurityProperties(@NotBlank @Size(min = 32) String integrationToken, @NotBlank @Size(min = 32) String auditToken) {
  @AssertTrue(message = "Integration and audit tokens must be different") public boolean isDistinct() {
    return integrationToken != null && !integrationToken.equals(auditToken);
  }
}
