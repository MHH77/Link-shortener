package org.mhh.auth;

import lombok.Getter;
import org.mhh.exception.ErrorResponse;
import org.springframework.http.HttpStatus;

@Getter
public class ApiFailure extends RuntimeException {
    private final int status;

    public ApiFailure(int status, String code) {
        super(code);
        this.status = status;
    }

    public ErrorResponse body(String path) {
        var error = new ErrorResponse(status, HttpStatus.valueOf(status).getReasonPhrase(), getMessage(), path);
        error.setCode(getMessage());
        return error;
    }
}
