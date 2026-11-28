package com.api.auth.service.user;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.Set;

public record UpdateRolesRequest(@NotEmpty Set<@NotNull Role> roles) {
}
