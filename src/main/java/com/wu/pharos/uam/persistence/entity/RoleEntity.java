package com.wu.pharos.uam.persistence.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "ipass_role", schema = "pharos_uam")
public class RoleEntity {
  @Id
  @Column(name = "entitlement_value", nullable = false, columnDefinition = "text")
  private String entitlementValue;
  @Column(name = "entitlement_type", nullable = false, columnDefinition = "text")
  private String entitlementType;
  @Column(name = "display_name", nullable = false, columnDefinition = "text")
  private String displayName;
  @Column(name = "role_description", nullable = false, columnDefinition = "text")
  private String roleDescription;
  @Column(name = "is_pharos_group", nullable = false, columnDefinition = "boolean")
  private boolean isPharosGroup;
  @Column(name = "is_available_for_request", nullable = false, columnDefinition = "boolean")
  private boolean isAvailableForRequest;
  @Column(name = "is_privileged", nullable = false, columnDefinition = "boolean")
  private boolean isPrivileged;
  @Column(name = "env", nullable = true, columnDefinition = "text")
  private String env;

  public RoleEntity() {
  }

  public String getEntitlementValue() {
    return entitlementValue;
  }

  public void setEntitlementValue(String value) {
    entitlementValue = value;
  }

  public String getEntitlementType() {
    return entitlementType;
  }

  public void setEntitlementType(String value) {
    entitlementType = value;
  }

  public String getDisplayName() {
    return displayName;
  }

  public void setDisplayName(String value) {
    displayName = value;
  }

  public String getRoleDescription() {
    return roleDescription;
  }

  public void setRoleDescription(String value) {
    roleDescription = value;
  }

  public boolean getIsPharosGroup() {
    return isPharosGroup;
  }

  public void setIsPharosGroup(boolean value) {
    isPharosGroup = value;
  }

  public boolean getIsAvailableForRequest() {
    return isAvailableForRequest;
  }

  public void setIsAvailableForRequest(boolean value) {
    isAvailableForRequest = value;
  }

  public boolean getIsPrivileged() {
    return isPrivileged;
  }

  public void setIsPrivileged(boolean value) {
    isPrivileged = value;
  }

  public String getEnv() {
    return env;
  }

  public void setEnv(String value) {
    env = value;
  }
}
