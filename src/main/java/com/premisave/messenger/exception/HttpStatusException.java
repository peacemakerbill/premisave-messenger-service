package com.premisave.messenger.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * An error the caller can act on, carrying its own HTTP status and code.
 * Rendered by HttpStatusExceptionHandler in the same shape as every other
 * error response.
 */
@Getter
public class HttpStatusException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final HttpStatus status;
    private final String code;

    public HttpStatusException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static HttpStatusException unauthorized(String message) {
        return new HttpStatusException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", message);
    }

    public static HttpStatusException forbidden(String message) {
        return new HttpStatusException(HttpStatus.FORBIDDEN, "FORBIDDEN", message);
    }

    public static HttpStatusException badRequest(String message) {
        return new HttpStatusException(HttpStatus.BAD_REQUEST, "BAD_REQUEST", message);
    }

    public static HttpStatusException conflict(String message) {
        return new HttpStatusException(HttpStatus.CONFLICT, "CONFLICT", message);
    }

    public static HttpStatusException notFound(String code, String message) {
        return new HttpStatusException(HttpStatus.NOT_FOUND, code, message);
    }

    /** The thing existed but is no longer usable, such as an expired or revoked invite link. */
    public static HttpStatusException gone(String code, String message) {
        return new HttpStatusException(HttpStatus.GONE, code, message);
    }

    public static HttpStatusException tooLarge(String message) {
        return new HttpStatusException(HttpStatus.CONTENT_TOO_LARGE, "FILE_TOO_LARGE", message);
    }

    public static HttpStatusException storageUnavailable(String message) {
        return new HttpStatusException(HttpStatus.SERVICE_UNAVAILABLE, "STORAGE_UNAVAILABLE", message);
    }
}