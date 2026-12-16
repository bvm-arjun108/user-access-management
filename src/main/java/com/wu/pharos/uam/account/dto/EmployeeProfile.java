package com.wu.pharos.uam.account.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.time.LocalDate;

public interface EmployeeProfile {
  String sourceSystem();

  String firstName();

  String middleName();

  String lastName();

  String email();

  String employmentStatus();

  LocalDate hireDate();

  LocalDate terminationDate();

  String employeeClass();

  String supplier();

  String companyName();

  String country();

  String businessUnit();

  String city();

  Instant employeeUpdatedAt();

  Instant employeeLastSyncedAt();

  Manager manager();

  JobDetails jobDetails();
}
