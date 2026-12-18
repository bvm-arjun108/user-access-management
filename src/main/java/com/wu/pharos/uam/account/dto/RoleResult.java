package com.wu.pharos.uam.account.dto;

import java.util.List;

public record RoleResult(String employeeId, List<String> entitlementValues, String status) {}
