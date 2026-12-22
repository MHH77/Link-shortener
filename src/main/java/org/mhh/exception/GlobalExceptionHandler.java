package org.mhh.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;

import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
    public ResponseEntity<ErrorResponse> status(org.springframework.web.server.ResponseStatusException ex, WebRequest request) {
        int status = ex.getStatusCode().value();
        String code = switch (status) {
            case 400 -> "VALIDATION_FAILED";
            case 403 -> "ACCESS_DENIED";
            case 409 -> "CONFLICT";
            default -> HttpStatus.valueOf(status).name();
        };
        var error = new org.mhh.auth.ApiFailure(status, code).body(request.getDescription(false).replace("uri=", ""));
        if (ex.getReason() != null) error.setMessage(ex.getReason());
        return ResponseEntity.status(status).body(error);
    }
    @ExceptionHandler(org.mhh.auth.ApiFailure.class)
    public ResponseEntity<ErrorResponse> failure(org.mhh.auth.ApiFailure ex, WebRequest request) {
        return ResponseEntity.status(ex.getStatus()).body(ex.body(request.getDescription(false).replace("uri=", "")));
    }

    @ExceptionHandler({org.springframework.http.converter.HttpMessageNotReadableException.class,
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
            org.springframework.web.bind.MissingServletRequestParameterException.class})
    public ResponseEntity<ErrorResponse> invalid(Exception ex, WebRequest request) {
        return failure(new org.mhh.auth.ApiFailure(400, "VALIDATION_FAILED"), request);
    }

    @ExceptionHandler(UrlNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleUrlNotFoundException(UrlNotFoundException ex, WebRequest request) {
        ErrorResponse errorResponse = new ErrorResponse(
                HttpStatus.NOT_FOUND.value(),
                HttpStatus.NOT_FOUND.getReasonPhrase(), // "Not Found"
                ex.getMessage(),
                request.getDescription(false).replace("uri=", "")
        );
        return new ResponseEntity<>(errorResponse, HttpStatus.NOT_FOUND);
    }

    @ExceptionHandler(DuplicateUrlException.class)
    public ResponseEntity<ErrorResponse> handleDuplicateUrlException(DuplicateUrlException ex, WebRequest request) {
        ErrorResponse errorResponse = new ErrorResponse(
                HttpStatus.CONFLICT.value(),
                HttpStatus.CONFLICT.getReasonPhrase(), // "Conflict"
                ex.getMessage(),
                request.getDescription(false).replace("uri=", "")
        );
        return new ResponseEntity<>(errorResponse, HttpStatus.CONFLICT);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidationExceptions(MethodArgumentNotValidException ex, WebRequest request) {
        String messages = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .collect(Collectors.joining(", "));

        ErrorResponse errorResponse = new ErrorResponse(
                HttpStatus.BAD_REQUEST.value(),
                HttpStatus.BAD_REQUEST.getReasonPhrase(), // "Bad Request"
                messages,
                request.getDescription(false).replace("uri=", "")
        );
        errorResponse.setCode("VALIDATION_FAILED");
        return new ResponseEntity<>(errorResponse, HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(LinkExpiredException.class)
    public ResponseEntity<ErrorResponse> handleExpired(LinkExpiredException ex, WebRequest request) {
        return ResponseEntity.status(HttpStatus.GONE).body(new ErrorResponse(
                410, "Gone", ex.getMessage(), request.getDescription(false).replace("uri=", "")));
    }

    @ExceptionHandler(org.springframework.dao.DataAccessException.class)
    public ResponseEntity<ErrorResponse> handleDatabaseFailure(Exception ex, WebRequest request) {
        org.slf4j.LoggerFactory.getLogger(getClass()).error("Database operation failed: {}", ex.getClass().getSimpleName());

        ErrorResponse errorResponse = new ErrorResponse(
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase(), // "Internal Server Error"
                "An internal server error occurred. Please try again later.", // پیام عمومی به کاربر
                request.getDescription(false).replace("uri=", "")
        );
        return new ResponseEntity<>(errorResponse, HttpStatus.INTERNAL_SERVER_ERROR);
    }
}
