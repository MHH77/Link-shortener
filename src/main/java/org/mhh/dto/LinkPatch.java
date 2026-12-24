package org.mhh.dto;

import jakarta.validation.constraints.Size;

public record LinkPatch(@Size(max=2048) String originalUrl, @Size(max=2048) String fallbackUrl,
                        Boolean enabled, Boolean clearFallback,
                        @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.WRITE_ONLY)
                        @io.swagger.v3.oas.annotations.media.Schema(description="Replace protection; nonblank, 4+ characters, max 72 UTF-8 bytes")
                        String password, Boolean clearPassword,
                        @Size(max=2048) String iosUrl, Boolean clearIos,
                        @Size(max=2048) String androidUrl, Boolean clearAndroid,
                        @Size(max=2048) String desktopUrl, Boolean clearDesktop,
                        @io.swagger.v3.oas.annotations.media.Schema(format="date-time", description="Inclusive start with offset")
                        @Size(max=40) String activeFrom, Boolean clearActiveFrom,
                        @io.swagger.v3.oas.annotations.media.Schema(format="date-time", description="Exclusive future end with offset")
                        @Size(max=40) String expiresAt, Boolean clearExpiration) {

    @Override public String toString() { return "LinkPatch[redacted]"; }
}
