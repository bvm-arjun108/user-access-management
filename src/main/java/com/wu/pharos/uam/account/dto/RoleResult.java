package com.wu.pharos.uam.account.dto;

import jakarta.validation.constraints.*;

public record RoleResult(String employeeId, String entitlementValue, String status) {}
