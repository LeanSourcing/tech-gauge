package com.lean.techgauge.user;

/** List filters; {@code search} matches the full name or the email address. */
record UserFilter(ApplicationRole role, Boolean active, String search) {
}
