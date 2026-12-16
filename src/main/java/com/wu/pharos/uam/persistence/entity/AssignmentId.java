package com.wu.pharos.uam.persistence.entity;

import jakarta.persistence.*;
import java.io.Serializable;
import java.util.Objects;

@Embeddable
public class AssignmentId implements Serializable {
  @Column(name = "employee_id", columnDefinition = "text")
  private String employeeId;
  @Column(name = "entitlement_value", columnDefinition = "text")
  private String entitlementValue;

  public AssignmentId() {
  }

  public AssignmentId(String employeeId, String entitlementValue) {
    this.employeeId = employeeId;
    this.entitlementValue = entitlementValue;
  }

  public String getEmployeeId() {
    return employeeId;
  }

  public String getEntitlementValue() {
    return entitlementValue;
  }

  @Override
  public boolean equals(Object value) {
    return value instanceof AssignmentId id && Objects.equals(employeeId, id.employeeId)
        && Objects.equals(entitlementValue, id.entitlementValue);
  }

  @Override
  public int hashCode() {
    return Objects.hash(employeeId, entitlementValue);
  }
}
