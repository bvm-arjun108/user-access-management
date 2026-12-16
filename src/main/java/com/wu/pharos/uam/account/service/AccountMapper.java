package com.wu.pharos.uam.account.service;

import com.wu.pharos.uam.account.dto.*;
import com.wu.pharos.uam.persistence.entity.*;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class AccountMapper {
  public static Instant micros(Instant value) {
    return value == null ? null : value.truncatedTo(ChronoUnit.MICROS);
  }

  public void apply(EmployeeEntity e, EmployeeProfile p) {
    e.setSourceSystem(p.sourceSystem());
    e.setFirstName(p.firstName());
    e.setMiddleName(p.middleName());
    e.setLastName(p.lastName());
    e.setEmail(p.email());
    e.setEmploymentStatus(p.employmentStatus());
    e.setHireDate(p.hireDate());
    e.setTerminationDate(p.terminationDate());
    e.setEmployeeClass(p.employeeClass());
    e.setSupplier(p.supplier());
    e.setCompanyName(p.companyName());
    e.setCountry(p.country());
    e.setBusinessUnit(p.businessUnit());
    e.setCity(p.city());
    e.setEmployeeUpdatedAt(micros(p.employeeUpdatedAt()));
    e.setEmployeeLastSyncedAt(micros(p.employeeLastSyncedAt()));
    e.setManagerEmployeeId(p.manager().employeeId());
    e.setManagerFirstName(p.manager().firstName());
    e.setManagerMiddleName(p.manager().middleName());
    e.setManagerLastName(p.manager().lastName());
    e.setDepartment(p.jobDetails().department());
    e.setJobCode(p.jobDetails().jobCode());
    e.setJobTitle(p.jobDetails().jobTitle());
    e.setJobFamilyGroup(p.jobDetails().jobFamilyGroup());
    e.setJobFamily(p.jobDetails().jobFamily());
  }

  public void apply(RoleEntity e, RoleRequest r) {
    e.setEntitlementValue(r.entitlementValue());
    e.setEntitlementType(r.entitlementType());
    e.setDisplayName(r.displayName());
    e.setRoleDescription(r.roleDescription());
    e.setIsPharosGroup(r.isPharosGroup());
    e.setIsAvailableForRequest(r.isAvailableForRequest());
    e.setIsPrivileged(r.isPrivileged());
  }

  public RoleResponse role(RoleEntity r) {
    return new RoleResponse(r.getEntitlementValue(), r.getEntitlementType(), r.getDisplayName(), r.getRoleDescription(),
        r.getIsPharosGroup(), r.getIsAvailableForRequest(), r.getIsPrivileged());
  }

  public AssignedRoleResponse assigned(RoleAssignmentEntity a) {
    RoleEntity r = a.getRole();
    return new AssignedRoleResponse(r.getEntitlementValue(), r.getEntitlementType(), r.getDisplayName(), r.getRoleDescription(),
        r.getIsPharosGroup(), r.getIsAvailableForRequest(), r.getIsPrivileged(), a.getAssignedAt());
  }

  public AccountResponse account(EmployeeEntity e, List<RoleAssignmentEntity> assignments) {
    return new AccountResponse(e.getEmployeeId(), e.getOktaAccountId(), e.getSourceSystem(), e.getFirstName(), e.getMiddleName(),
        e.getLastName(), e.getEmail(), e.getEmploymentStatus(), e.getHireDate(), e.getTerminationDate(), e.getEmployeeClass(),
        e.getSupplier(), e.getCompanyName(), e.getCountry(), e.getBusinessUnit(), e.getCity(), e.getEmployeeUpdatedAt(),
        e.getEmployeeLastSyncedAt(),
        new Manager(e.getManagerEmployeeId(), e.getManagerFirstName(), e.getManagerMiddleName(), e.getManagerLastName()),
        new JobDetails(e.getDepartment(), e.getJobCode(), e.getJobTitle(), e.getJobFamilyGroup(), e.getJobFamily()), e.getAccountStatus(),
        e.getStatusChangedAt(), assignments.stream().map(this::assigned).toList());
  }
}
