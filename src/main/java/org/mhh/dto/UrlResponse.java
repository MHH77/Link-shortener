package org.mhh.dto;

import lombok.Data;

import java.time.ZonedDateTime;

/**
 * @auther:MHEsfandiari
 */

@Data
public class UrlResponse {
    private String originalUrl;
    private String shortUrl;
    private String shortCode;
    private ZonedDateTime expirationDate;
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    private Long clickCount;
}
