package com.wu.pharos.uam.account.dto;

import jakarta.validation.constraints.*;
import java.util.List;

public record RolePage(List<RoleResponse> roles, int page, int size, boolean hasNext) {}
