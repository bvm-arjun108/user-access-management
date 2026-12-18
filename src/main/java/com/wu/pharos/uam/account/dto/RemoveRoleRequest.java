package com.wu.pharos.uam.account.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotEmpty;
import java.time.Instant;
import java.util.List;

public record RemoveRoleRequest(@NotEmpty @JsonProperty(required = true) List<String> entitlementValues,
    @JsonProperty(required = true) Instant removedAt) {}
