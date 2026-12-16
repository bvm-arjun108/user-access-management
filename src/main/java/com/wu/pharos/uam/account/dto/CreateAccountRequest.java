package com.wu.pharos.uam.account.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record CreateAccountRequest(
    @NotBlank @Size(max = 128) @Pattern(regexp = "^\\S(?:.*\\S)?$") @JsonProperty(required = true) String employeeId,
    @NotBlank @Size(max = 128) @Pattern(regexp = "^\\S(?:.*\\S)?$") @JsonProperty(required = true) String oktaAccountId,
    @NotNull @Pattern(regexp = "WORKDAY|VNDLY") @JsonProperty(required = true) String sourceSystem,
    @NotBlank @Size(max = 200) @JsonProperty(required = true) String firstName,
    @Size(min = 1, max = 200) @Pattern(regexp = ".*\\S.*") @JsonProperty(required = true) String middleName,
    @NotBlank @Size(max = 200) @JsonProperty(required = true) String lastName, @Email @Size(min = 1, max = 254) String email,
    @NotNull @Pattern(regexp = "ACTIVE") @JsonProperty(required = true) String employmentStatus,
    @NotNull @JsonProperty(required = true) LocalDate hireDate, @Null @JsonProperty(required = true) LocalDate terminationDate,
    @NotBlank @Size(max = 100) @JsonProperty(required = true) String employeeClass,
    @Size(min = 1, max = 300) @Pattern(regexp = ".*\\S.*") String supplier,
    @NotBlank @Size(max = 200) @JsonProperty(required = true) String companyName,
    @NotBlank @Size(max = 200) @JsonProperty(required = true) String country,
    @NotBlank @Size(max = 200) @JsonProperty(required = true) String businessUnit,
    @NotBlank @Size(max = 200) @JsonProperty(required = true) String city, Instant employeeUpdatedAt,
    @NotNull @JsonProperty(required = true) Instant employeeLastSyncedAt, @NotNull @Valid @JsonProperty(required = true) Manager manager,
    @NotNull @Valid @JsonProperty(required = true) JobDetails jobDetails,
    @NotNull @Size(min = 1) @JsonProperty(required = true) List<@NotNull @Valid RoleRequest> iPassRoles) implements EmployeeProfile {}
