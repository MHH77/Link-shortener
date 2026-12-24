package org.mhh.dto;

import jakarta.validation.constraints.Size;

public record LinkPatch(@Size(max=2048) String originalUrl, @Size(max=2048) String fallbackUrl,
                        Boolean enabled, Boolean clearFallback,
                        @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.WRITE_ONLY)
                        @io.swagger.v3.oas.annotations.media.Schema(description="Replace protection; nonblank, 4+ characters, max 72 UTF-8 bytes")
                        String password, Boolean clearPassword) {
    public boolean changesPassword() {
        return password != null || Boolean.TRUE.equals(clearPassword);
    }

    @Override public String toString() { return "LinkPatch[redacted]"; }
}
