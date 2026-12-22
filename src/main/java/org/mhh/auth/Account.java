package org.mhh.auth;

import java.time.Instant;
import java.util.UUID;

record Account(UUID id, String email, String displayName, Role role, Status status,
               Instant createdAt, Instant updatedAt, Instant lastLogin) {
    enum Role { USER, ADMIN }
    enum Status { ACTIVE, DISABLED }
}
