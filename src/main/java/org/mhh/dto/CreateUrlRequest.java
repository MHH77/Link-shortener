package org.mhh.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.ZonedDateTime;

/**
 * @auther:MHEsfandiari
 */

@Data
public class CreateUrlRequest {

    @NotBlank(message = "Original URL cannot be empty.")
    @Size(max = 2048)
    private String originalUrl;

    @Pattern(regexp = "[a-z0-9][a-z0-9-]{2,39}", message = "Use 3 to 40 lowercase letters, digits or hyphens, starting with a letter or digit.")
    private String alias;

    @Future(message = "Expiration date must be in the future.")
    private ZonedDateTime expirationDate;
    private ZonedDateTime expiresAt;
    private java.time.Instant activeFrom;
    private Long maxClicks;
    @lombok.ToString.Exclude
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.WRITE_ONLY)
    private String password;
    private String iosUrl;
    private String androidUrl;
    private String desktopUrl;
    private String fallbackUrl;

    public boolean usesPremium() {
        return expiresAt != null || activeFrom != null || maxClicks != null || password != null
                || iosUrl != null || androidUrl != null || desktopUrl != null || fallbackUrl != null
                || expirationDate != null;
    }

}
