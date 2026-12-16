package com.wu.pharos.uam.audit.controller;

import com.wu.pharos.uam.audit.dto.AuditEventPage;
import com.wu.pharos.uam.audit.service.AuditService;
import com.wu.pharos.uam.common.web.RequestParameters;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/audit-events")
public class AuditController {
  private final AuditService service;

  public AuditController(AuditService service) {
    this.service = service;
  }

  @GetMapping
  public AuditEventPage list(@RequestParam(required = false) String employeeId, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "100") int size) {
    RequestParameters.page(page, size);
    if (employeeId != null) {
      RequestParameters.employeeId(employeeId);
    }
    return service.list(employeeId, page, size);
  }
}
