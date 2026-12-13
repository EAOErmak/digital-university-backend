package kz.digitaluniversity.digital_university.handler;

import org.slf4j.MDC;

public record ApiError(String code, String message, String correlationId) {
    public static ApiError of(String code, String message) {
        return new ApiError(code, message, MDC.get("correlationId"));
    }
}
