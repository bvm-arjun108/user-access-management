package com.wu.pharos.uam.persistence.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "audit_event", schema = "pharos_uam")
public class AuditEventEntity {
  @Id
  @Column(name = "event_id", nullable = false, columnDefinition = "uuid")
  private UUID eventId;
  @Column(name = "account_lifecycle_id", nullable = false, columnDefinition = "uuid")
  private UUID accountLifecycleId;
  @Column(name = "employee_id", nullable = false, columnDefinition = "text")
  private String employeeId;
  @Column(name = "action", nullable = false, columnDefinition = "text")
  private String action;
  @Column(name = "effective_at", nullable = true, columnDefinition = "timestamptz")
  private Instant effectiveAt;
  @Column(name = "processed_at", nullable = false, columnDefinition = "timestamptz")
  private Instant processedAt;
  @Column(name = "performed_by", nullable = false, columnDefinition = "text")
  private String performedBy;
  @Column(name = "correlation_id", nullable = false, columnDefinition = "uuid")
  private UUID correlationId;
  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "before_snapshot", nullable = true, columnDefinition = "jsonb")
  private String beforeSnapshot;
  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "after_snapshot", nullable = true, columnDefinition = "jsonb")
  private String afterSnapshot;

  public AuditEventEntity() {
  }

  public UUID getEventId() {
    return eventId;
  }

  public void setEventId(UUID value) {
    eventId = value;
  }

  public UUID getAccountLifecycleId() {
    return accountLifecycleId;
  }

  public void setAccountLifecycleId(UUID value) {
    accountLifecycleId = value;
  }

  public String getEmployeeId() {
    return employeeId;
  }

  public void setEmployeeId(String value) {
    employeeId = value;
  }

  public String getAction() {
    return action;
  }

  public void setAction(String value) {
    action = value;
  }

  public Instant getEffectiveAt() {
    return effectiveAt;
  }

  public void setEffectiveAt(Instant value) {
    effectiveAt = value;
  }

  public Instant getProcessedAt() {
    return processedAt;
  }

  public void setProcessedAt(Instant value) {
    processedAt = value;
  }

  public String getPerformedBy() {
    return performedBy;
  }

  public void setPerformedBy(String value) {
    performedBy = value;
  }

  public UUID getCorrelationId() {
    return correlationId;
  }

  public void setCorrelationId(UUID value) {
    correlationId = value;
  }

  public String getBeforeSnapshot() {
    return beforeSnapshot;
  }

  public void setBeforeSnapshot(String value) {
    beforeSnapshot = value;
  }

  public String getAfterSnapshot() {
    return afterSnapshot;
  }

  public void setAfterSnapshot(String value) {
    afterSnapshot = value;
  }
}
