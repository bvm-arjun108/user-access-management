package com.wu.pharos.uam.audit.dto;

import java.time.Instant;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

public record AuditEventResponse(UUID eventId, UUID userProfileLifecycleId, String employeeId, String action, Instant effectiveAt,
    Instant processedAt, String performedBy, UUID correlationId, JsonNode before, JsonNode after) {}
