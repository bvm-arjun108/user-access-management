package com.wu.pharos.uam.persistence.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "employee", schema = "pharos_uam")
public class EmployeeEntity {
  @Id
  @Column(name = "employee_id", nullable = false, columnDefinition = "text")
  private String employeeId;
  @Column(name = "okta_account_id", nullable = false, columnDefinition = "text")
  private String oktaAccountId;
  @Column(name = "account_lifecycle_id", nullable = false, columnDefinition = "uuid")
  private UUID accountLifecycleId;
  @Column(name = "account_status", nullable = false, columnDefinition = "text")
  private String accountStatus;
  @Column(name = "status_changed_at", nullable = false, columnDefinition = "timestamptz")
  private Instant statusChangedAt;
  @Column(name = "source_system", nullable = false, columnDefinition = "text")
  private String sourceSystem;
  @Column(name = "first_name", nullable = false, columnDefinition = "text")
  private String firstName;
  @Column(name = "middle_name", nullable = true, columnDefinition = "text")
  private String middleName;
  @Column(name = "last_name", nullable = false, columnDefinition = "text")
  private String lastName;
  @Column(name = "email", nullable = true, columnDefinition = "text")
  private String email;
  @Column(name = "employment_status", nullable = false, columnDefinition = "text")
  private String employmentStatus;
  @Column(name = "hire_date", nullable = false, columnDefinition = "date")
  private LocalDate hireDate;
  @Column(name = "termination_date", nullable = true, columnDefinition = "date")
  private LocalDate terminationDate;
  @Column(name = "employee_class", nullable = false, columnDefinition = "text")
  private String employeeClass;
  @Column(name = "supplier", nullable = true, columnDefinition = "text")
  private String supplier;
  @Column(name = "company_name", nullable = false, columnDefinition = "text")
  private String companyName;
  @Column(name = "country", nullable = false, columnDefinition = "text")
  private String country;
  @Column(name = "business_unit", nullable = false, columnDefinition = "text")
  private String businessUnit;
  @Column(name = "city", nullable = false, columnDefinition = "text")
  private String city;
  @Column(name = "employee_updated_at", nullable = true, columnDefinition = "timestamptz")
  private Instant employeeUpdatedAt;
  @Column(name = "employee_last_synced_at", nullable = false, columnDefinition = "timestamptz")
  private Instant employeeLastSyncedAt;
  @Column(name = "manager_employee_id", nullable = false, columnDefinition = "text")
  private String managerEmployeeId;
  @Column(name = "manager_first_name", nullable = false, columnDefinition = "text")
  private String managerFirstName;
  @Column(name = "manager_middle_name", nullable = true, columnDefinition = "text")
  private String managerMiddleName;
  @Column(name = "manager_last_name", nullable = false, columnDefinition = "text")
  private String managerLastName;
  @Column(name = "department", nullable = true, columnDefinition = "text")
  private String department;
  @Column(name = "job_code", nullable = true, columnDefinition = "text")
  private String jobCode;
  @Column(name = "job_title", nullable = true, columnDefinition = "text")
  private String jobTitle;
  @Column(name = "job_family_group", nullable = true, columnDefinition = "text")
  private String jobFamilyGroup;
  @Column(name = "job_family", nullable = true, columnDefinition = "text")
  private String jobFamily;

  public EmployeeEntity() {
  }

  public String getEmployeeId() {
    return employeeId;
  }

  public void setEmployeeId(String value) {
    employeeId = value;
  }

  public String getOktaAccountId() {
    return oktaAccountId;
  }

  public void setOktaAccountId(String value) {
    oktaAccountId = value;
  }

  public UUID getAccountLifecycleId() {
    return accountLifecycleId;
  }

  public void setAccountLifecycleId(UUID value) {
    accountLifecycleId = value;
  }

  public String getAccountStatus() {
    return accountStatus;
  }

  public void setAccountStatus(String value) {
    accountStatus = value;
  }

  public Instant getStatusChangedAt() {
    return statusChangedAt;
  }

  public void setStatusChangedAt(Instant value) {
    statusChangedAt = value;
  }

  public String getSourceSystem() {
    return sourceSystem;
  }

  public void setSourceSystem(String value) {
    sourceSystem = value;
  }

  public String getFirstName() {
    return firstName;
  }

  public void setFirstName(String value) {
    firstName = value;
  }

  public String getMiddleName() {
    return middleName;
  }

  public void setMiddleName(String value) {
    middleName = value;
  }

  public String getLastName() {
    return lastName;
  }

  public void setLastName(String value) {
    lastName = value;
  }

  public String getEmail() {
    return email;
  }

  public void setEmail(String value) {
    email = value;
  }

  public String getEmploymentStatus() {
    return employmentStatus;
  }

  public void setEmploymentStatus(String value) {
    employmentStatus = value;
  }

  public LocalDate getHireDate() {
    return hireDate;
  }

  public void setHireDate(LocalDate value) {
    hireDate = value;
  }

  public LocalDate getTerminationDate() {
    return terminationDate;
  }

  public void setTerminationDate(LocalDate value) {
    terminationDate = value;
  }

  public String getEmployeeClass() {
    return employeeClass;
  }

  public void setEmployeeClass(String value) {
    employeeClass = value;
  }

  public String getSupplier() {
    return supplier;
  }

  public void setSupplier(String value) {
    supplier = value;
  }

  public String getCompanyName() {
    return companyName;
  }

  public void setCompanyName(String value) {
    companyName = value;
  }

  public String getCountry() {
    return country;
  }

  public void setCountry(String value) {
    country = value;
  }

  public String getBusinessUnit() {
    return businessUnit;
  }

  public void setBusinessUnit(String value) {
    businessUnit = value;
  }

  public String getCity() {
    return city;
  }

  public void setCity(String value) {
    city = value;
  }

  public Instant getEmployeeUpdatedAt() {
    return employeeUpdatedAt;
  }

  public void setEmployeeUpdatedAt(Instant value) {
    employeeUpdatedAt = value;
  }

  public Instant getEmployeeLastSyncedAt() {
    return employeeLastSyncedAt;
  }

  public void setEmployeeLastSyncedAt(Instant value) {
    employeeLastSyncedAt = value;
  }

  public String getManagerEmployeeId() {
    return managerEmployeeId;
  }

  public void setManagerEmployeeId(String value) {
    managerEmployeeId = value;
  }

  public String getManagerFirstName() {
    return managerFirstName;
  }

  public void setManagerFirstName(String value) {
    managerFirstName = value;
  }

  public String getManagerMiddleName() {
    return managerMiddleName;
  }

  public void setManagerMiddleName(String value) {
    managerMiddleName = value;
  }

  public String getManagerLastName() {
    return managerLastName;
  }

  public void setManagerLastName(String value) {
    managerLastName = value;
  }

  public String getDepartment() {
    return department;
  }

  public void setDepartment(String value) {
    department = value;
  }

  public String getJobCode() {
    return jobCode;
  }

  public void setJobCode(String value) {
    jobCode = value;
  }

  public String getJobTitle() {
    return jobTitle;
  }

  public void setJobTitle(String value) {
    jobTitle = value;
  }

  public String getJobFamilyGroup() {
    return jobFamilyGroup;
  }

  public void setJobFamilyGroup(String value) {
    jobFamilyGroup = value;
  }

  public String getJobFamily() {
    return jobFamily;
  }

  public void setJobFamily(String value) {
    jobFamily = value;
  }
}
