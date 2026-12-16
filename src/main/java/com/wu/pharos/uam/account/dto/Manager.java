package com.wu.pharos.uam.account.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.*;

public record Manager(@NotBlank @Size(max = 128) @Pattern(regexp = "^\\S(?:.*\\S)?$") @JsonProperty(required = true) String employeeId,
    @NotBlank @Size(max = 200) @JsonProperty(required = true) String firstName,
    @Size(min = 1, max = 200) @Pattern(regexp = ".*\\S.*") @JsonProperty(required = true) String middleName,
    @NotBlank @Size(max = 200) @JsonProperty(required = true) String lastName) {}
