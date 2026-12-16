package com.wu.pharos.uam.account.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.*;
import java.time.Instant;

public record StatusRequest(@NotNull @Pattern(regexp = "ENABLED|DISABLED") @JsonProperty(required = true) String accountStatus,
    @JsonProperty(required = true) Instant statusEffectiveAt) {}
