package com.wu.pharos.uam.account.controller;

import com.wu.pharos.uam.account.dto.RolePage;
import com.wu.pharos.uam.account.service.AccountService;
import com.wu.pharos.uam.common.web.RequestParameters;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/roles")
public class RoleController {
  private final AccountService service;

  public RoleController(AccountService service) {
    this.service = service;
  }

  @GetMapping
  public RolePage list(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "100") int size) {
    RequestParameters.page(page, size);
    return service.listRoles(page, size);
  }
}
