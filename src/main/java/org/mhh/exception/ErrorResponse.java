package org.mhh.exception;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ErrorResponse {

    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'")
    private LocalDateTime timestamp;
    private int status;
    private String error;
    private String message;
    private String path;
    private String code;

    public ErrorResponse(int status, String error, String message, String path) {
        this.timestamp = LocalDateTime.now(java.time.ZoneOffset.UTC);
        this.status = status;
        this.code = org.springframework.http.HttpStatus.valueOf(status).name();
        this.error = error;
        this.message = message;
        this.path = path;
    }
}
