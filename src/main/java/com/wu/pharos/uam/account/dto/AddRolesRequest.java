package com.wu.pharos.uam.account.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record AddRolesRequest(@NotEmpty List<@NotNull @Valid RoleRequest> roles) {
  @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
  public AddRolesRequest {
  }
}
