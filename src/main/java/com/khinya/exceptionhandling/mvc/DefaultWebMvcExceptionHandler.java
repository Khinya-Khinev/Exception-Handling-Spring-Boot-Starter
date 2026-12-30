package com.khinya.exceptionhandling.mvc;

import com.khinya.exceptionhandling.helpers.ProblemDetailResponse;
import org.jspecify.annotations.NonNull;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.Map;
import java.util.stream.Collectors;

@Order(Ordered.HIGHEST_PRECEDENCE + 10)
@RestControllerAdvice
public class DefaultWebMvcExceptionHandler {

    private static final String NOT_READABLE_ERROR_CODE = "validation.not-readable-message";
    private static final String NOT_READABLE_TITLE = "Bad Request";
    private static final String NOT_READABLE_DETAIL = "Malformed JSON request or invalid data format";

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleHttpMessageNotReadable(HttpMessageNotReadableException exc) {
        return ProblemDetailResponse
                .of(HttpStatus.BAD_REQUEST, NOT_READABLE_ERROR_CODE, NOT_READABLE_TITLE)
                .detail(NOT_READABLE_DETAIL)
                .build();
    }

    private static final String VALIDATION_ERROR_CODE = "validation.bad-request";
    private static final String VALIDATION_TITLE = "Validation failed";
    private static final String VALIDATION_DETAIL = "One or more fields failed validation";

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleMethodArgumentNotValid(
            @NonNull MethodArgumentNotValidException ex
    ) {
        ProblemDetail problemDetail = ProblemDetailResponse.of(
                        HttpStatus.BAD_REQUEST,
                        VALIDATION_ERROR_CODE,
                        VALIDATION_TITLE
                )
                .detail(VALIDATION_DETAIL)
                .invalidParams(extractErrors(ex))
                .build();

        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(problemDetail);
    }

    private static final String MISSING_PARAMETER_ERROR_CODE = "validation.missing-parameter";
    private static final String MISSING_PARAMETER_TITLE = "Missing Request Parameter";
    private static final String MISSING_PARAMETER_DETAIL_FORMAT = "Required parameter '%s' of type '%s' is missing";

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ProblemDetail handleMissingServletRequestParameter(MissingServletRequestParameterException ex) {
        String detail = String.format(MISSING_PARAMETER_DETAIL_FORMAT,
                ex.getParameterName(), ex.getParameterType());

        return ProblemDetailResponse
                .of(HttpStatus.BAD_REQUEST, MISSING_PARAMETER_ERROR_CODE, MISSING_PARAMETER_TITLE)
                .detail(detail)
                .build();
    }

    private static final String TYPE_MISMATCH_ERROR_CODE = "validation.type-mismatch";
    private static final String TYPE_MISMATCH_TITLE = "Argument Type Mismatch";
    private static final String TYPE_MISMATCH_DETAIL_FORMAT = "Parameter '%s' should be of type '%s'";
    private static final String UNKNOWN_TYPE = "unknown";

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail handleMethodArgumentTypeMismatch(MethodArgumentTypeMismatchException ex) {
        String requiredType = ex.getRequiredType() != null
                ? ex.getRequiredType().getSimpleName()
                : UNKNOWN_TYPE;
        String detail = String.format(TYPE_MISMATCH_DETAIL_FORMAT, ex.getName(), requiredType);

        return ProblemDetailResponse
                .of(HttpStatus.BAD_REQUEST, TYPE_MISMATCH_ERROR_CODE, TYPE_MISMATCH_TITLE)
                .detail(detail)
                .build();
    }

    private static final String NOT_FOUND_ERROR_CODE = "resource.not-found";
    private static final String NOT_FOUND_TITLE = "Resource Not Found";
    private static final String NOT_FOUND_DETAIL_PREFIX = "Endpoint or static resource not found: ";

    @ExceptionHandler(NoResourceFoundException.class)
    public ProblemDetail handleNoResourceFound(NoResourceFoundException ex) {
        return ProblemDetailResponse
                .of(HttpStatus.NOT_FOUND, NOT_FOUND_ERROR_CODE, NOT_FOUND_TITLE)
                .detail(NOT_FOUND_DETAIL_PREFIX + ex.getResourcePath())
                .build();
    }

    private static final String METHOD_NOT_ALLOWED_ERROR_CODE = "http.method-not-allowed";
    private static final String METHOD_NOT_ALLOWED_TITLE = "Method Not Allowed";
    private static final String METHOD_NOT_ALLOWED_DETAIL_FORMAT = "HTTP method '%s' is not supported for this endpoint";

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ProblemDetail handleHttpRequestMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
        String detail = String.format(METHOD_NOT_ALLOWED_DETAIL_FORMAT, ex.getMethod());

        return ProblemDetailResponse
                .of(HttpStatus.METHOD_NOT_ALLOWED, METHOD_NOT_ALLOWED_ERROR_CODE, METHOD_NOT_ALLOWED_TITLE)
                .detail(detail)
                .build();
    }

    private static final String UNSUPPORTED_MEDIA_TYPE_ERROR_CODE = "http.unsupported-media-type";
    private static final String UNSUPPORTED_MEDIA_TYPE_TITLE = "Unsupported Media Type";
    private static final String UNSUPPORTED_MEDIA_TYPE_DETAIL_FORMAT = "Content-Type '%s' is not supported";

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ProblemDetail handleHttpMediaTypeNotSupported(HttpMediaTypeNotSupportedException ex) {
        String detail = String.format(UNSUPPORTED_MEDIA_TYPE_DETAIL_FORMAT, ex.getContentType());

        return ProblemDetailResponse
                .of(HttpStatus.UNSUPPORTED_MEDIA_TYPE, UNSUPPORTED_MEDIA_TYPE_ERROR_CODE, UNSUPPORTED_MEDIA_TYPE_TITLE)
                .detail(detail)
                .build();
    }

    private static final String STATUS_ERROR_CODE = "http.status-error";
    private static final String STATUS_DEFAULT_DETAIL = "Request failed";

    @ExceptionHandler(ResponseStatusException.class)
    public ProblemDetail handleResponseStatus(ResponseStatusException ex) {
        HttpStatus status = HttpStatus.valueOf(ex.getStatusCode().value());

        return ProblemDetailResponse
                .of(status, STATUS_ERROR_CODE, status.getReasonPhrase())
                .detail(ex.getReason() != null ? ex.getReason() : STATUS_DEFAULT_DETAIL)
                .build();
    }

    private static final String INVALID_VALUE_DEFAULT_MESSAGE = "Invalid value";
    private static final String MESSAGE_MERGE_DELIMITER = " | ";

    private Map<String, String> extractErrors(MethodArgumentNotValidException ex) {
        return ex.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.toMap(
                        FieldError::getField,
                        e -> e.getDefaultMessage() != null
                                ? e.getDefaultMessage()
                                : INVALID_VALUE_DEFAULT_MESSAGE,
                        this::mergeMessages
                ));
    }

    private String mergeMessages(String existing, String replacement) {
        return existing + MESSAGE_MERGE_DELIMITER + replacement;
    }
}