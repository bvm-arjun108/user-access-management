package com.wu.pharos.uam.audit.service;

import com.wu.pharos.uam.account.dto.AccountResponse;
import com.wu.pharos.uam.audit.dto.*;
import com.wu.pharos.uam.common.web.CorrelationIdFilter;
import com.wu.pharos.uam.persistence.entity.*;
import com.wu.pharos.uam.persistence.repository.AuditRepository;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import tools.jackson.databind.*;
import tools.jackson.databind.node.ObjectNode;

@Service
public class AuditService {
  private final AuditRepository repository;
  private final ObjectMapper mapper;

  public AuditService(AuditRepository repository, ObjectMapper mapper) {
    this.repository = repository;
    this.mapper = mapper;
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void record(EmployeeEntity employee, String action, Instant effectiveAt, Instant processedAt, AccountResponse before,
      AccountResponse after) {
    AuditEventEntity event = new AuditEventEntity();
    event.setEventId(UUID.randomUUID());
    event.setAccountLifecycleId(employee.getAccountLifecycleId());
    event.setEmployeeId(employee.getEmployeeId());
    event.setAction(action);
    event.setEffectiveAt(effectiveAt);
    event.setProcessedAt(processedAt);
    String caller = MDC.get(CorrelationIdFilter.CALLER_KEY);
    event.setPerformedBy(caller == null || caller.isBlank() ? CorrelationIdFilter.UNATTRIBUTED_CALLER : caller);
    event.setCorrelationId(UUID.fromString(MDC.get(CorrelationIdFilter.MDC_KEY)));
    event.setBeforeSnapshot(before == null ? null : mapper.writeValueAsString(before));
    event.setAfterSnapshot(after == null ? null : mapper.writeValueAsString(after));
    repository.saveAndFlush(event);
  }

  @Transactional(readOnly = true)
  public AuditEventPage list(String employeeId, int page, int size) {
    var pageable = PageRequest.of(page, size, Sort.by(Sort.Order.desc("processedAt"), Sort.Order.desc("eventId")));
    var events = employeeId == null ? repository.findAllBy(pageable) : repository.findByEmployeeId(employeeId, pageable);
    return new AuditEventPage(events.stream().map(this::response).toList(), page, size, events.hasNext());
  }

  private AuditEventResponse response(AuditEventEntity e) {
    return new AuditEventResponse(e.getEventId(), e.getAccountLifecycleId(), e.getEmployeeId(), e.getAction(), e.getEffectiveAt(),
        e.getProcessedAt(), e.getPerformedBy(), e.getCorrelationId(), snapshot(e.getBeforeSnapshot()), snapshot(e.getAfterSnapshot()));
  }

  private JsonNode snapshot(String value) {
    if (value == null) {
      return null;
    }
    JsonNode snapshot = mapper.readTree(value);
    // Present old snapshots with the current API field name without rewriting stored history.
    if (snapshot instanceof ObjectNode object) {
      JsonNode legacyStatus = object.remove("accountStatus");
      if (legacyStatus != null && !object.has("userProfileStatus")) {
        object.set("userProfileStatus", legacyStatus);
      }
    }
    return snapshot;
  }
}
