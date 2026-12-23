package com.hourlyhire.shared.security;

import java.util.Set;
import java.util.UUID;

/** The principal every module sees. Identity sets it after validating a token. */
public record AuthenticatedUser(UUID accountId, Set<String> roles) {
}