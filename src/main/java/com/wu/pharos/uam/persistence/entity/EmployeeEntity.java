package com.wu.pharos.uam.persistence.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Column;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "employee", schema = "pharos_uam")
public class EmployeeEntity {
  @Id
  @Column(name = "employee_id", nullable = false, columnDefinition = "text")
  private String employeeId;
  @Column(name = "okta_account_id", nullable = true, columnDefinition = "text")
  private String oktaAccountId;
  @Column(name = "source_system", nullable = true, columnDefinition = "text")
  private String sourceSystem;
  @Column(name = "first_name", nullable = true, columnDefinition = "text")
  private String firstName;
  @Column(name = "middle_name", nullable = true, columnDefinition = "text")
  private String middleName;
  @Column(name = "last_name", nullable = true, columnDefinition = "text")
  private String lastName;
  @Column(name = "email", nullable = true, columnDefinition = "text")
  private String email;
  @Column(name = "employment_status", nullable = false, columnDefinition = "text")
  private String employmentStatus;
  @Column(name = "hire_date", nullable = true)
  private LocalDate hireDate;
  @Column(name = "termination_date", nullable = true)
  private LocalDate terminationDate;
  @Column(name = "employee_class", nullable = true, columnDefinition = "text")
  private String employeeClass;
  @Column(name = "company_name", nullable = true, columnDefinition = "text")
  private String companyName;
  @Column(name = "country", nullable = true, columnDefinition = "text")
  private String country;
  @Column(name = "business_unit", nullable = true, columnDefinition = "text")
  private String businessUnit;
  @Column(name = "city", nullable = true, columnDefinition = "text")
  private String city;
  @Column(name = "manager_employee_id", nullable = true, columnDefinition = "text")
  private String managerEmployeeId;
  @Column(name = "manager_first_name", nullable = true, columnDefinition = "text")
  private String managerFirstName;
  @Column(name = "manager_middle_name", nullable = true, columnDefinition = "text")
  private String managerMiddleName;
  @Column(name = "manager_last_name", nullable = true, columnDefinition = "text")
  private String managerLastName;
  @Column(name = "supplier", nullable = true, columnDefinition = "text")
  private String supplier;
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
  @Column(name = "employee_last_synced_at", nullable = true)
  private Instant employeeLastSyncedAt;
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  public EmployeeEntity() {
  }

  public String getEmployeeId() {
    return employeeId;
  }

  public void setEmployeeId(String employeeId) {
    this.employeeId = employeeId;
  }

  public String getOktaAccountId() {
    return oktaAccountId;
  }

  public void setOktaAccountId(String oktaAccountId) {
    this.oktaAccountId = oktaAccountId;
  }

  public String getSourceSystem() {
    return sourceSystem;
  }

  public void setSourceSystem(String sourceSystem) {
    this.sourceSystem = sourceSystem;
  }

  public String getFirstName() {
    return firstName;
  }

  public void setFirstName(String firstName) {
    this.firstName = firstName;
  }

  public String getMiddleName() {
    return middleName;
  }

  public void setMiddleName(String middleName) {
    this.middleName = middleName;
  }

  public String getLastName() {
    return lastName;
  }

  public void setLastName(String lastName) {
    this.lastName = lastName;
  }

  public String getEmail() {
    return email;
  }

  public void setEmail(String email) {
    this.email = email;
  }

  public String getEmploymentStatus() {
    return employmentStatus;
  }

  public void setEmploymentStatus(String employmentStatus) {
    this.employmentStatus = employmentStatus;
  }

  public LocalDate getHireDate() {
    return hireDate;
  }

  public void setHireDate(LocalDate hireDate) {
    this.hireDate = hireDate;
  }

  public LocalDate getTerminationDate() {
    return terminationDate;
  }

  public void setTerminationDate(LocalDate terminationDate) {
    this.terminationDate = terminationDate;
  }

  public String getEmployeeClass() {
    return employeeClass;
  }

  public void setEmployeeClass(String employeeClass) {
    this.employeeClass = employeeClass;
  }

  public String getCompanyName() {
    return companyName;
  }

  public void setCompanyName(String companyName) {
    this.companyName = companyName;
  }

  public String getCountry() {
    return country;
  }

  public void setCountry(String country) {
    this.country = country;
  }

  public String getBusinessUnit() {
    return businessUnit;
  }

  public void setBusinessUnit(String businessUnit) {
    this.businessUnit = businessUnit;
  }

  public String getCity() {
    return city;
  }

  public void setCity(String city) {
    this.city = city;
  }

  public String getManagerEmployeeId() {
    return managerEmployeeId;
  }

  public void setManagerEmployeeId(String managerEmployeeId) {
    this.managerEmployeeId = managerEmployeeId;
  }

  public String getManagerFirstName() {
    return managerFirstName;
  }

  public void setManagerFirstName(String managerFirstName) {
    this.managerFirstName = managerFirstName;
  }

  public String getManagerMiddleName() {
    return managerMiddleName;
  }

  public void setManagerMiddleName(String managerMiddleName) {
    this.managerMiddleName = managerMiddleName;
  }

  public String getManagerLastName() {
    return managerLastName;
  }

  public void setManagerLastName(String managerLastName) {
    this.managerLastName = managerLastName;
  }

  public String getSupplier() {
    return supplier;
  }

  public void setSupplier(String supplier) {
    this.supplier = supplier;
  }

  public String getDepartment() {
    return department;
  }

  public void setDepartment(String department) {
    this.department = department;
  }

  public String getJobCode() {
    return jobCode;
  }

  public void setJobCode(String jobCode) {
    this.jobCode = jobCode;
  }

  public String getJobTitle() {
    return jobTitle;
  }

  public void setJobTitle(String jobTitle) {
    this.jobTitle = jobTitle;
  }

  public String getJobFamilyGroup() {
    return jobFamilyGroup;
  }

  public void setJobFamilyGroup(String jobFamilyGroup) {
    this.jobFamilyGroup = jobFamilyGroup;
  }

  public String getJobFamily() {
    return jobFamily;
  }

  public void setJobFamily(String jobFamily) {
    this.jobFamily = jobFamily;
  }

  public Instant getEmployeeLastSyncedAt() {
    return employeeLastSyncedAt;
  }

  public void setEmployeeLastSyncedAt(Instant employeeLastSyncedAt) {
    this.employeeLastSyncedAt = employeeLastSyncedAt;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(Instant createdAt) {
    this.createdAt = createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }

  @PrePersist
  void initializeTimestamps() {
    Instant now = Instant.now();
    createdAt = now;
    updatedAt = now;
  }

  @PreUpdate
  void updateTimestamp() {
    updatedAt = Instant.now();
  }
}
