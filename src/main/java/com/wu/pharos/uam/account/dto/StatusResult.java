package com.wu.pharos.uam.account.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;

public record StatusResult(String employeeId, String userProfileStatus, Instant statusChangedAt, String status) {}
