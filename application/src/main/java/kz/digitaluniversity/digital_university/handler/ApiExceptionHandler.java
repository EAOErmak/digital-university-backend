package kz.digitaluniversity.digital_university.handler;

import kz.digitaluniversity.digital_university.enrollment.domain.*;
import kz.digitaluniversity.digital_university.auth.service.DuplicateEmailException;
import kz.digitaluniversity.digital_university.course.service.CourseNotFoundException;
import kz.digitaluniversity.digital_university.user.service.UserNotFoundException;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class ApiExceptionHandler {
    private ResponseEntity<ApiError> error(int status, String code, String message) {
        return ResponseEntity.status(status).body(ApiError.of(code, message));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> validation(MethodArgumentNotValidException ex) {
        var field = ex.getBindingResult().getFieldError();
        return error(
                400,
                "VALIDATION",
                field == null
                        ? "invalid request"
                        : field.getField() + ": " + field.getDefaultMessage());
    }

    @ExceptionHandler({
        HttpMessageNotReadableException.class,
        MethodArgumentTypeMismatchException.class,
        IllegalArgumentException.class
    })
    ResponseEntity<ApiError> invalid() {
        return error(400, "VALIDATION", "invalid request field");
    }

    @ExceptionHandler({
        EnrollmentNotFound.class,
        CourseNotFoundException.class,
        UserNotFoundException.class,
        NoResourceFoundException.class
    })
    ResponseEntity<ApiError> missing() {
        return error(404, "NOT_FOUND", "resource not found");
    }

    @ExceptionHandler(DuplicateEnrollment.class)
    ResponseEntity<ApiError> duplicate() {
        return error(409, "DUPLICATE", "enrollment already registered");
    }

    @ExceptionHandler(DuplicateEmailException.class)
    ResponseEntity<ApiError> duplicateEmail() {
        return error(409, "DUPLICATE_EMAIL", "email already registered");
    }

    @ExceptionHandler({IllegalStateException.class, OptimisticLockingFailureException.class})
    ResponseEntity<ApiError> transition() {
        return error(409, "CONFLICT", "enrollment transition not allowed");
    }

    @ExceptionHandler(BadCredentialsException.class)
    ResponseEntity<ApiError> login() {
        return error(401, "UNAUTHENTICATED", "bad username or password");
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiError> denied() {
        return error(403, "FORBIDDEN", "not allowed for your role");
    }

    @ExceptionHandler(DownstreamUnavailable.class)
    ResponseEntity<ApiError> unavailable() {
        return error(503, "DOWNSTREAM", "downstream unavailable");
    }

    @ExceptionHandler(DownstreamRejected.class)
    ResponseEntity<ApiError> rejected() {
        return error(422, "DOWNSTREAM_REJECTED", "downstream rejected the request");
    }

    @ExceptionHandler({
        org.springframework.web.HttpRequestMethodNotSupportedException.class,
        org.springframework.web.HttpMediaTypeNotSupportedException.class,
        org.springframework.web.HttpMediaTypeNotAcceptableException.class
    })
    ResponseEntity<ApiError> httpRequest(Exception ex) {
        return error(
                ((org.springframework.web.ErrorResponse) ex).getStatusCode().value(),
                "VALIDATION",
                "unsupported request method or media type");
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> bug() {
        return error(500, "INTERNAL", "internal error");
    }
}
