package com.wu.pharos.uam.account.dto;

import jakarta.validation.constraints.*;
import java.util.List;

public record AccountPage(List<AccountResponse> userProfiles, int page, int size, boolean hasNext) {}
