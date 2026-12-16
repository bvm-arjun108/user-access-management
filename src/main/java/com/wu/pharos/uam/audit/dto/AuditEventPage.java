package com.wu.pharos.uam.audit.dto;

import java.util.List;

public record AuditEventPage(List<AuditEventResponse> auditEvents, int page, int size, boolean hasNext) {}
