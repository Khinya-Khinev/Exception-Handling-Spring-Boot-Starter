package com.khinya.exceptionhandling.mvc;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class DefaultWebMvcExceptionHandlerTest {

    private final DefaultWebMvcExceptionHandler handler = new DefaultWebMvcExceptionHandler();

    @SuppressWarnings("unused")
    private void dummyTargetMethod(String param) { /* test method */ }

    private MethodParameter createMethodParameter() throws NoSuchMethodException {
        Method method = getClass().getDeclaredMethod("dummyTargetMethod", String.class);
        return new MethodParameter(method, 0);
    }

    @Nested
    class HandleMethodArgumentNotValid {

        @Test
        void handleMethodArgumentNotValid_WithSingleFieldError_ReturnsBadRequestEntity() throws Exception {
            MethodParameter parameter = createMethodParameter();
            BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "target");
            bindingResult.addError(new FieldError("target", "email", "must be a valid email"));
            MethodArgumentNotValidException ex = new MethodArgumentNotValidException(parameter, bindingResult);

            ResponseEntity<ProblemDetail> response = handler.handleMethodArgumentNotValid(ex);

            assertThat(response).isNotNull();
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());

            @SuppressWarnings("unchecked")
            Map<String, String> invalidParams = (Map<String, String>) response.getBody().getProperties().get("invalid_params");
            assertThat(invalidParams).containsEntry("email", "must be a valid email");
        }

        @Test
        void handleMethodArgumentNotValid_WithNullDefaultMessage_UsesFallbackMessage() throws Exception {
            MethodParameter parameter = createMethodParameter();
            BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "target");
            bindingResult.addError(new FieldError("target", "username", null));
            MethodArgumentNotValidException ex = new MethodArgumentNotValidException(parameter, bindingResult);

            ResponseEntity<ProblemDetail> response = handler.handleMethodArgumentNotValid(ex);

            assertThat(response).isNotNull();
            assertThat(response.getBody()).isNotNull();

            @SuppressWarnings("unchecked")
            Map<String, String> invalidParams = (Map<String, String>) response.getBody().getProperties().get("invalid_params");
            assertThat(invalidParams).containsEntry("username", "Invalid value");
        }

        @Test
        void handleMethodArgumentNotValid_WithMultipleErrorsForSameField_MergesMessages() throws Exception {
            MethodParameter parameter = createMethodParameter();
            BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "target");
            bindingResult.addError(new FieldError("target", "password", "must be at least 8 characters"));
            bindingResult.addError(new FieldError("target", "password", "must contain at least one digit"));
            MethodArgumentNotValidException ex = new MethodArgumentNotValidException(parameter, bindingResult);

            ResponseEntity<ProblemDetail> response = handler.handleMethodArgumentNotValid(ex);

            assertThat(response).isNotNull();
            assertThat(response.getBody()).isNotNull();

            @SuppressWarnings("unchecked")
            Map<String, String> invalidParams = (Map<String, String>) response.getBody().getProperties().get("invalid_params");
            assertThat(invalidParams).containsEntry("password", "must be at least 8 characters | must contain at least one digit");
        }

        @Test
        void handleMethodArgumentNotValid_WithMultipleDistinctFields_ContainsAllFieldErrors() throws Exception {
            MethodParameter parameter = createMethodParameter();
            BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "target");
            bindingResult.addError(new FieldError("target", "email", "must not be blank"));
            bindingResult.addError(new FieldError("target", "age", "must be 18 or older"));
            MethodArgumentNotValidException ex = new MethodArgumentNotValidException(parameter, bindingResult);

            ResponseEntity<ProblemDetail> response = handler.handleMethodArgumentNotValid(ex);

            assertThat(response).isNotNull();
            assertThat(response.getBody()).isNotNull();

            @SuppressWarnings("unchecked")
            Map<String, String> invalidParams = (Map<String, String>) response.getBody().getProperties().get("invalid_params");
            assertThat(invalidParams)
                    .containsEntry("email", "must not be blank")
                    .containsEntry("age", "must be 18 or older");
        }
    }

    @Nested
    class HandleHttpMessageNotReadable {

        @Test
        void handleHttpMessageNotReadable_ReturnsBadRequestProblemDetail() {
            HttpMessageNotReadableException ex = new HttpMessageNotReadableException("JSON parse error: Unexpected character", new HttpInputMessage() {
                @Override
                public InputStream getBody() {
                    return new ByteArrayInputStream("some unreadable json ".getBytes(StandardCharsets.UTF_8));
                }

                @Override
                public HttpHeaders getHeaders() {
                    return null;
                }
            });

            ProblemDetail result = handler.handleHttpMessageNotReadable(ex);

            assertThat(result).isNotNull();
            assertThat(result.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
            assertThat(result.getProperties()).containsEntry("error_code", "validation.not-readable-message");
        }
    }

    @Nested
    class HandleMissingServletRequestParameter {

        @Test
        void handleMissingServletRequestParameter_ReturnsBadRequestWithFormattedDetail() {
            MissingServletRequestParameterException ex = new MissingServletRequestParameterException("userId", "Long");

            ProblemDetail result = handler.handleMissingServletRequestParameter(ex);

            assertThat(result).isNotNull();
            assertThat(result.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
            assertThat(result.getDetail()).isEqualTo("Required parameter 'userId' of type 'Long' is missing");
            assertThat(result.getProperties()).containsEntry("error_code", "validation.missing-parameter");
        }
    }

    @Nested
    class HandleMethodArgumentTypeMismatch {

        @Test
        void handleMethodArgumentTypeMismatch_WithKnownType_ReturnsBadRequestWithSimpleTypeName() throws Exception {
            MethodParameter parameter = createMethodParameter();
            MethodArgumentTypeMismatchException ex = new MethodArgumentTypeMismatchException(
                    "abc", Long.class, "id", parameter, new NumberFormatException()
            );

            ProblemDetail result = handler.handleMethodArgumentTypeMismatch(ex);

            assertThat(result).isNotNull();
            assertThat(result.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
            assertThat(result.getDetail()).isEqualTo("Parameter 'id' should be of type 'Long'");
            assertThat(result.getProperties()).containsEntry("error_code", "validation.type-mismatch");
        }

        @Test
        void handleMethodArgumentTypeMismatch_WithNullType_ReturnsUnknownType() throws Exception {
            MethodParameter parameter = createMethodParameter();
            MethodArgumentTypeMismatchException ex = new MethodArgumentTypeMismatchException(
                    "abc", null, "id", parameter, new IllegalArgumentException()
            );

            ProblemDetail result = handler.handleMethodArgumentTypeMismatch(ex);

            assertThat(result).isNotNull();
            assertThat(result.getDetail()).isEqualTo("Parameter 'id' should be of type 'unknown'");
        }
    }

    @Nested
    class HandleNoResourceFound {

        @Test
        void handleNoResourceFound_ReturnsNotFoundWithResourcePathInDetail() {
            NoResourceFoundException ex = new NoResourceFoundException(HttpMethod.GET, "/api/unknown", "/api/unknown");

            ProblemDetail result = handler.handleNoResourceFound(ex);

            assertThat(result).isNotNull();
            assertThat(result.getStatus()).isEqualTo(HttpStatus.NOT_FOUND.value());
            assertThat(result.getDetail()).isEqualTo("Endpoint or static resource not found: /api/unknown");
            assertThat(result.getProperties()).containsEntry("error_code", "resource.not-found");
        }
    }

    @Nested
    class HandleHttpRequestMethodNotSupported {

        @Test
        void handleHttpRequestMethodNotSupported_ReturnsMethodNotAllowedWithMethodInDetail() {
            HttpRequestMethodNotSupportedException ex = new HttpRequestMethodNotSupportedException("POST", List.of("GET"));

            ProblemDetail result = handler.handleHttpRequestMethodNotSupported(ex);

            assertThat(result).isNotNull();
            assertThat(result.getStatus()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED.value());
            assertThat(result.getDetail()).isEqualTo("HTTP method 'POST' is not supported for this endpoint");
            assertThat(result.getProperties()).containsEntry("error_code", "http.method-not-allowed");
        }
    }

    @Nested
    class HandleHttpMediaTypeNotSupported {

        @Test
        void handleHttpMediaTypeNotSupported_ReturnsUnsupportedMediaTypeWithContentTypeInDetail() {
            HttpMediaTypeNotSupportedException ex = new HttpMediaTypeNotSupportedException(
                    MediaType.APPLICATION_XML, List.of(MediaType.APPLICATION_JSON)
            );

            ProblemDetail result = handler.handleHttpMediaTypeNotSupported(ex);

            assertThat(result).isNotNull();
            assertThat(result.getStatus()).isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE.value());
            assertThat(result.getDetail()).isEqualTo("Content-Type 'application/xml' is not supported");
            assertThat(result.getProperties()).containsEntry("error_code", "http.unsupported-media-type");
        }
    }

    @Nested
    class HandleResponseStatus {

        @Test
        void handleResponseStatus_WithReason_ReturnsStatusAndReasonAsDetail() {
            ResponseStatusException ex = new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");

            ProblemDetail result = handler.handleResponseStatus(ex);

            assertThat(result).isNotNull();
            assertThat(result.getStatus()).isEqualTo(HttpStatus.FORBIDDEN.value());
            assertThat(result.getDetail()).isEqualTo("Access denied");
            assertThat(result.getProperties()).containsEntry("error_code", "http.status-error");
        }

        @Test
        void handleResponseStatus_WithoutReason_ReturnsDefaultDetail() {
            ResponseStatusException ex = new ResponseStatusException(HttpStatus.CONFLICT);

            ProblemDetail result = handler.handleResponseStatus(ex);

            assertThat(result).isNotNull();
            assertThat(result.getStatus()).isEqualTo(HttpStatus.CONFLICT.value());
            assertThat(result.getDetail()).isEqualTo("Request failed");
        }
    }
}