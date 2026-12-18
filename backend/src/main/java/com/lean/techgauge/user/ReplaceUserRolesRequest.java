package com.lean.techgauge.user;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.Set;

record ReplaceUserRolesRequest(@NotEmpty Set<@NotNull ApplicationRole> roles, @NotNull Long version) {
}
