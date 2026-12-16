package com.wu.pharos.uam.account.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.*;
import java.time.Instant;

public record AssignedRoleResponse(
    @NotBlank @Size(max = 128) @Pattern(regexp = "^[A-Za-z0-9]+$") @JsonProperty(required = true) String entitlementValue,
    @NotBlank @Size(max = 100) @JsonProperty(required = true) String entitlementType,
    @NotBlank @Size(max = 200) @JsonProperty(required = true) String displayName,
    @NotBlank @Size(max = 1000) @JsonProperty(required = true) String roleDescription,
    @NotNull @AssertTrue @JsonProperty(required = true) Boolean isPharosGroup,
    @NotNull @JsonProperty(required = true) Boolean isAvailableForRequest, @NotNull @JsonProperty(required = true) Boolean isPrivileged,
    Instant assignedAt) {}
