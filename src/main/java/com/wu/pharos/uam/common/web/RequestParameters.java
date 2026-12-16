package com.wu.pharos.uam.common.web;

import com.wu.pharos.uam.common.error.ApiException;

public final class RequestParameters {
  private RequestParameters() {
  }

  public static void employeeId(String value) {
    if (value == null || value.length() > 128 || !value.matches("^\\S(?:.*\\S)?$")) {
      throw ApiException.invalid("employeeId must not be blank or have surrounding whitespace and must not exceed 128 characters.");
    }
  }

  public static void entitlementValue(String value) {
    if (value == null || !value.matches("[A-Za-z0-9]{1,128}")) {
      throw ApiException.invalid("entitlementValue must be an alphanumeric identifier, not a display name.");
    }
  }

  public static void roleDisplayName(String value) {
    if (value != null && (value.isBlank() || value.length() > 200)) {
      throw ApiException.invalid("roleDisplayName must not be blank and must not exceed 200 characters when supplied.");
    }
  }

  public static void page(int page, int size) {
    if (page < 0 || size < 1 || size > 500) {
      throw ApiException.invalid("page must be zero or greater; size must be between 1 and 500.");
    }
  }
}
