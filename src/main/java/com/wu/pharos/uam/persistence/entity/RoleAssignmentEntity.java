package com.wu.pharos.uam.persistence.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "employee_role_assignment", schema = "pharos_uam")
public class RoleAssignmentEntity {
  @EmbeddedId
  private AssignmentId id;
  @MapsId("employeeId")
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "employee_id", foreignKey = @ForeignKey(name = "fk_assignment_employee"))
  private EmployeeEntity employee;
  @MapsId("entitlementValue")
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "entitlement_value", foreignKey = @ForeignKey(name = "fk_assignment_role"))
  private RoleEntity role;
  @Column(name = "assigned_at")
  private Instant assignedAt;

  public RoleAssignmentEntity() {
  }

  public RoleAssignmentEntity(EmployeeEntity employee, RoleEntity role, Instant assignedAt) {
    this.id = new AssignmentId(employee.getEmployeeId(), role.getEntitlementValue());
    this.employee = employee;
    this.role = role;
    this.assignedAt = assignedAt;
  }

  public AssignmentId getId() {
    return id;
  }

  public EmployeeEntity getEmployee() {
    return employee;
  }

  public RoleEntity getRole() {
    return role;
  }

  public Instant getAssignedAt() {
    return assignedAt;
  }
}
