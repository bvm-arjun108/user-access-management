package com.wu.pharos.uam.account.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;

public record TerminateResult(String employeeId, Instant terminatedAt, Instant processedAt, String status) {}
