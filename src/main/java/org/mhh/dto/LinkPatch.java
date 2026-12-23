package org.mhh.dto;

import jakarta.validation.constraints.Size;

public record LinkPatch(@Size(max=2048) String originalUrl, @Size(max=2048) String fallbackUrl,
                        Boolean enabled, Boolean clearFallback) {}
