package com.wu.pharos.uam.persistence.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Column;
import jakarta.persistence.Id;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "employee_role_assignment", schema = "pharos_uam")
public class EmployeeRoleAssignmentEntity {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "assignment_id", nullable = false)
  private UUID assignmentId;
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "employee_id", nullable = false)
  private EmployeeEntity employee;
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "role_id", nullable = false)
  private IpassRoleEntity role;
  @Column(name = "assigned_at")
  private Instant assignedAt;
  @Column(name = "first_observed_at", nullable = false)
  private Instant firstObservedAt;
  @Column(name = "removal_observed_at", nullable = true)
  private Instant removalObservedAt;
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "assignment_event_id", nullable = false)
  private IpassEventEntity assignmentEvent;
  @ManyToOne(fetch = FetchType.LAZY, optional = true)
  @JoinColumn(name = "removal_event_id", nullable = true)
  private IpassEventEntity removalEvent;

  public EmployeeRoleAssignmentEntity() {
  }

  public UUID getAssignmentId() {
    return assignmentId;
  }

  public void setAssignmentId(UUID assignmentId) {
    this.assignmentId = assignmentId;
  }

  public EmployeeEntity getEmployee() {
    return employee;
  }

  public void setEmployee(EmployeeEntity employee) {
    this.employee = employee;
  }

  public IpassRoleEntity getRole() {
    return role;
  }

  public void setRole(IpassRoleEntity role) {
    this.role = role;
  }

  public Instant getAssignedAt() {
    return assignedAt;
  }

  public void setAssignedAt(Instant assignedAt) {
    this.assignedAt = assignedAt;
  }

  public Instant getFirstObservedAt() {
    return firstObservedAt;
  }

  public void setFirstObservedAt(Instant firstObservedAt) {
    this.firstObservedAt = firstObservedAt;
  }

  public Instant getRemovalObservedAt() {
    return removalObservedAt;
  }

  public void setRemovalObservedAt(Instant removalObservedAt) {
    this.removalObservedAt = removalObservedAt;
  }

  public IpassEventEntity getAssignmentEvent() {
    return assignmentEvent;
  }

  public void setAssignmentEvent(IpassEventEntity assignmentEvent) {
    this.assignmentEvent = assignmentEvent;
  }

  public IpassEventEntity getRemovalEvent() {
    return removalEvent;
  }

  public void setRemovalEvent(IpassEventEntity removalEvent) {
    this.removalEvent = removalEvent;
  }
}
