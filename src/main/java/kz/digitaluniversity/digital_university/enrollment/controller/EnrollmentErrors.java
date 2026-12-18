package kz.digitaluniversity.digital_university.enrollment.controller;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.slf4j.LoggerFactory;

@RestControllerAdvice(assignableTypes = EnrollmentController.class)
public class EnrollmentErrors {
    @ExceptionHandler({DataAccessResourceFailureException.class, CannotCreateTransactionException.class})
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    public Map<String,String> unavailable(RuntimeException error) {
        LoggerFactory.getLogger(EnrollmentErrors.class).error("Enrollment storage unavailable", error);
        return Map.of("error", "Enrollment storage temporarily unavailable");
    }
    @ExceptionHandler(DataAccessException.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public Map<String,String> storage(DataAccessException error) {
        LoggerFactory.getLogger(EnrollmentErrors.class).error("Enrollment storage operation failed", error);
        return Map.of("error", "Enrollment storage operation failed");
    }
    @ExceptionHandler({IllegalStateException.class, ConcurrencyFailureException.class})
    @ResponseStatus(HttpStatus.CONFLICT)
    public Map<String, String> conflict(RuntimeException error) {
        return Map.of("error", "Enrollment transition conflicts with its current state");
    }
    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> invalid(IllegalArgumentException error) {
        return Map.of("error", "Invalid enrollment request");
    }
}
