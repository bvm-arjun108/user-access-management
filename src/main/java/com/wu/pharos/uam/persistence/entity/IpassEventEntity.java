package com.wu.pharos.uam.persistence.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Column;
import jakarta.persistence.Id;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "ipass_event", schema = "pharos_uam")
public class IpassEventEntity {
  @Id
  @Column(name = "event_id", nullable = false, updatable = false)
  private UUID eventId;
  @Column(name = "event_type", nullable = false, columnDefinition = "text", updatable = false)
  private String eventType;
  @Column(name = "employee_id", nullable = false, columnDefinition = "text", updatable = false)
  private String employeeId;
  @Column(name = "okta_account_id", nullable = true, columnDefinition = "text", updatable = false)
  private String oktaAccountId;
  @Column(name = "event_effective_at", nullable = false, updatable = false)
  private Instant eventEffectiveAt;
  @Column(name = "received_at", nullable = false, updatable = false)
  private Instant receivedAt;
  @Column(name = "processing_status", nullable = false, columnDefinition = "text")
  private String processingStatus;
  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "payload", nullable = false, columnDefinition = "jsonb", updatable = false)
  private String payload;
  @Column(name = "error_code", nullable = true, columnDefinition = "text")
  private String errorCode;
  @Column(name = "error_message", nullable = true, columnDefinition = "text")
  private String errorMessage;

  public IpassEventEntity() {
  }

  public UUID getEventId() {
    return eventId;
  }

  public void setEventId(UUID eventId) {
    this.eventId = eventId;
  }

  public String getEventType() {
    return eventType;
  }

  public void setEventType(String eventType) {
    this.eventType = eventType;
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

  public Instant getEventEffectiveAt() {
    return eventEffectiveAt;
  }

  public void setEventEffectiveAt(Instant eventEffectiveAt) {
    this.eventEffectiveAt = eventEffectiveAt;
  }

  public Instant getReceivedAt() {
    return receivedAt;
  }

  public void setReceivedAt(Instant receivedAt) {
    this.receivedAt = receivedAt;
  }

  public String getProcessingStatus() {
    return processingStatus;
  }

  public void setProcessingStatus(String processingStatus) {
    this.processingStatus = processingStatus;
  }

  public String getPayload() {
    return payload;
  }

  public void setPayload(String payload) {
    this.payload = payload;
  }

  public String getErrorCode() {
    return errorCode;
  }

  public void setErrorCode(String errorCode) {
    this.errorCode = errorCode;
  }

  public String getErrorMessage() {
    return errorMessage;
  }

  public void setErrorMessage(String errorMessage) {
    this.errorMessage = errorMessage;
  }
}
