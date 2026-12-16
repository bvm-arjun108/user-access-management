package com.wu.pharos.uam.account.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.*;
import java.time.Instant;

public record TerminateRequest(@JsonProperty(required = true) Instant terminatedAt) {}
