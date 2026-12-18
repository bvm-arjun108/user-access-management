package com.wu.pharos.uam.account.controller;

import com.wu.pharos.uam.account.dto.*;
import com.wu.pharos.uam.account.service.AccountService;
import com.wu.pharos.uam.common.web.RequestParameters;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/v1/userProfile")
public class AccountController {
  private final AccountService service;

  public AccountController(AccountService service) {
    this.service = service;
  }

  @GetMapping
  public AccountPage list(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "100") int size,
      @RequestParam(required = false) String roleDisplayName) {
    RequestParameters.page(page, size);
    RequestParameters.roleDisplayName(roleDisplayName);
    return service.list(page, size, roleDisplayName);
  }

  @GetMapping("/{employeeId}")
  public AccountResponse get(@PathVariable String employeeId) {
    RequestParameters.employeeId(employeeId);
    return service.get(employeeId);
  }

  @PostMapping
  public AccountResult create(@Valid @RequestBody CreateAccountRequest body) {
    return service.create(body);
  }

  @PutMapping("/{employeeId}")
  public AccountResult update(@PathVariable String employeeId, @Valid @RequestBody UpdateAccountRequest body) {
    RequestParameters.employeeId(employeeId);
    return service.update(employeeId, body);
  }

  @PostMapping("/{employeeId}/roles")
  public RoleResult addRoles(@PathVariable String employeeId, @Valid @RequestBody AddRolesRequest body) {
    RequestParameters.employeeId(employeeId);
    return service.addRoles(employeeId, body.roles());
  }

  @DeleteMapping("/{employeeId}/roles")
  public RoleResult removeRoles(@PathVariable String employeeId, @Valid @RequestBody RemoveRoleRequest body) {
    RequestParameters.employeeId(employeeId);
    body.entitlementValues().forEach(RequestParameters::entitlementValue);
    return service.removeRoles(employeeId, body);
  }

  @PutMapping("/{employeeId}/status")
  public StatusResult status(@PathVariable String employeeId, @Valid @RequestBody StatusRequest body) {
    RequestParameters.employeeId(employeeId);
    return service.status(employeeId, body);
  }

  @DeleteMapping("/{employeeId}")
  public TerminateResult terminate(@PathVariable String employeeId, @Valid @RequestBody TerminateRequest body) {
    RequestParameters.employeeId(employeeId);
    return service.terminate(employeeId, body);
  }
}
