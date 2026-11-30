package com.wu.pharos.uam.persistence.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Column;
import jakarta.persistence.Id;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ipass_role", schema = "pharos_uam")
public class IpassRoleEntity {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "role_id", nullable = false)
  private UUID roleId;
  @Column(name = "entitlement_value", nullable = false, columnDefinition = "text")
  private String entitlementValue;
  @Column(name = "entitlement_type", nullable = false, columnDefinition = "text")
  private String entitlementType;
  @Column(name = "role_name", nullable = false, columnDefinition = "text")
  private String roleName;
  @Column(name = "display_name", nullable = false, columnDefinition = "text")
  private String displayName;
  @Column(name = "env", nullable = true, columnDefinition = "text")
  private String env;
  @Column(name = "role_description", nullable = false, columnDefinition = "text")
  private String roleDescription;
  @Column(name = "is_pharos_group", nullable = false)
  private boolean isPharosGroup;
  @Column(name = "is_available_for_request", nullable = false)
  private boolean isAvailableForRequest;
  @Column(name = "is_privileged", nullable = false)
  private boolean isPrivileged;
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  public IpassRoleEntity() {
  }

  public UUID getRoleId() {
    return roleId;
  }

  public void setRoleId(UUID roleId) {
    this.roleId = roleId;
  }

  public String getEntitlementValue() {
    return entitlementValue;
  }

  public void setEntitlementValue(String entitlementValue) {
    this.entitlementValue = entitlementValue;
  }

  public String getEntitlementType() {
    return entitlementType;
  }

  public void setEntitlementType(String entitlementType) {
    this.entitlementType = entitlementType;
  }

  public String getRoleName() {
    return roleName;
  }

  public void setRoleName(String roleName) {
    this.roleName = roleName;
  }

  public String getDisplayName() {
    return displayName;
  }

  public void setDisplayName(String displayName) {
    this.displayName = displayName;
  }

  public String getEnv() {
    return env;
  }

  public void setEnv(String env) {
    this.env = env;
  }

  public String getRoleDescription() {
    return roleDescription;
  }

  public void setRoleDescription(String roleDescription) {
    this.roleDescription = roleDescription;
  }

  public boolean getIsPharosGroup() {
    return isPharosGroup;
  }

  public void setIsPharosGroup(boolean isPharosGroup) {
    this.isPharosGroup = isPharosGroup;
  }

  public boolean getIsAvailableForRequest() {
    return isAvailableForRequest;
  }

  public void setIsAvailableForRequest(boolean isAvailableForRequest) {
    this.isAvailableForRequest = isAvailableForRequest;
  }

  public boolean getIsPrivileged() {
    return isPrivileged;
  }

  public void setIsPrivileged(boolean isPrivileged) {
    this.isPrivileged = isPrivileged;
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
