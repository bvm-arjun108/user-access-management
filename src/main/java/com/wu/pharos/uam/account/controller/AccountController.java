package com.wu.pharos.uam.account.controller;

import com.wu.pharos.uam.account.dto.*;
import com.wu.pharos.uam.account.service.AccountService;
import com.wu.pharos.uam.common.web.RequestParameters;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/accounts")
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

  @PutMapping("/{employeeId}/profile")
  public AccountResult update(@PathVariable String employeeId, @Valid @RequestBody UpdateAccountRequest body) {
    RequestParameters.employeeId(employeeId);
    return service.update(employeeId, body);
  }

  @PostMapping("/{employeeId}/roles")
  public RoleResult addRole(@PathVariable String employeeId, @Valid @RequestBody RoleRequest body) {
    RequestParameters.employeeId(employeeId);
    return service.addRole(employeeId, body);
  }

  @DeleteMapping("/{employeeId}/roles/{entitlementValue}")
  public RoleResult removeRole(@PathVariable String employeeId, @PathVariable String entitlementValue,
      @Valid @RequestBody RemoveRoleRequest body) {
    RequestParameters.employeeId(employeeId);
    RequestParameters.entitlementValue(entitlementValue);
    return service.removeRole(employeeId, entitlementValue, body);
  }

  @PutMapping("/{employeeId}/status")
  public StatusResult status(@PathVariable String employeeId, @Valid @RequestBody StatusRequest body) {
    RequestParameters.employeeId(employeeId);
    return service.status(employeeId, body);
  }

  @DeleteMapping("/{employeeId}/terminate")
  public TerminateResult terminate(@PathVariable String employeeId, @Valid @RequestBody TerminateRequest body) {
    RequestParameters.employeeId(employeeId);
    return service.terminate(employeeId, body);
  }
}
