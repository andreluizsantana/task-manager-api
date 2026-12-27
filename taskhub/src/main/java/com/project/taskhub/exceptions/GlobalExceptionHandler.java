package com.project.taskhub.exceptions;

import jakarta.servlet.http.HttpServletResponse;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {
    public static ProblemDetail problem(HttpStatus status, String message) {
        var result = ProblemDetail.forStatusAndDetail(status, message);
        result.setProperty("message", message);
        result.setProperty("timestamp", LocalDateTime.now());
        result.setProperty("errors", Map.of());
        return result;
    }

    @ExceptionHandler(TaskStateException.class)
    ProblemDetail invalidTransition(TaskStateException ex) {
        return problem(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler(TaskNotFoundException.class)
    ProblemDetail missing(TaskNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(TaskRecurrenceException.class)
    ProblemDetail invalid(TaskRecurrenceException ex) {
        return problem(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail validation(MethodArgumentNotValidException ex) {
        var result = problem(HttpStatus.BAD_REQUEST, "Requisição inválida.");
        var errors = new LinkedHashMap<String, String>();
        ex.getFieldErrors().forEach(e -> errors.putIfAbsent(e.getField(), e.getDefaultMessage()));
        result.setProperty("errors", errors);
        return result;
    }

    @ExceptionHandler(AuthenticationException.class)
    ProblemDetail authentication(HttpServletResponse response) {
        response.setHeader("WWW-Authenticate", "Bearer");
        log.warn("Falha de autenticação");
        return problem(HttpStatus.UNAUTHORIZED, "Credenciais inválidas.");
    }

    @ExceptionHandler({
        DataIntegrityViolationException.class,
        OptimisticLockingFailureException.class
    })
    ProblemDetail conflict() {
        return problem(HttpStatus.CONFLICT, "Conflito com dados existentes.");
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail unexpected(Exception ex, HttpServletResponse response) {
        if (ex instanceof org.springframework.web.ErrorResponse error) {
            error.getHeaders()
                    .forEach(
                            (key, values) ->
                                    values.forEach(value -> response.addHeader(key, value)));
            var status = HttpStatus.valueOf(error.getStatusCode().value());
            return problem(status, status.getReasonPhrase());
        }
        if (ex instanceof HttpMessageNotReadableException || ex instanceof TypeMismatchException)
            return problem(HttpStatus.BAD_REQUEST, "Requisição inválida.");
        log.error("Falha interna: {}", ex.getClass().getSimpleName());
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Erro interno no servidor.");
    }
}
