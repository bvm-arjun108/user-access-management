package com.wu.pharos.uam.account.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.*;

public record JobDetails(@Size(min = 1, max = 300) @Pattern(regexp = ".*\\S.*") @JsonProperty(required = true) String department,
    @Size(min = 1, max = 300) @Pattern(regexp = ".*\\S.*") @JsonProperty(required = true) String jobCode,
    @Size(min = 1, max = 300) @Pattern(regexp = ".*\\S.*") @JsonProperty(required = true) String jobTitle,
    @Size(min = 1, max = 300) @Pattern(regexp = ".*\\S.*") @JsonProperty(required = true) String jobFamilyGroup,
    @Size(min = 1, max = 300) @Pattern(regexp = ".*\\S.*") @JsonProperty(required = true) String jobFamily) {}
