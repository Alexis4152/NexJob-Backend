package com.nexjob.platform.exception;

import com.nexjob.platform.dto.ApiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Manejador centralizado de excepciones alineado con RFC 7807 (Problem Details for HTTP APIs),
 * preservando a la vez el contrato {@link ApiResponse} ({@code success, message, fieldErrors}).
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError fe : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.putIfAbsent(fe.getField(), fe.getDefaultMessage());
        }
        String msg = ex.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining(", "));
        return ResponseEntity.badRequest().body(ApiResponse.validationError(msg, fieldErrors));
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNotFound(ResourceNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ApiResponse.problem(HttpStatus.NOT_FOUND, "resource-not-found", "Recurso no encontrado", ex.getMessage()));
    }

    @ExceptionHandler(DuplicateResourceException.class)
    public ResponseEntity<ApiResponse<Void>> handleDuplicate(DuplicateResourceException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiResponse.problem(HttpStatus.CONFLICT, "duplicate-resource", "Recurso duplicado", ex.getMessage()));
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<ApiResponse<Void>> handleOptimisticLock(ObjectOptimisticLockingFailureException ex) {
        log.warn("Conflicto de concurrencia optimista: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiResponse.problem(
                        HttpStatus.CONFLICT,
                        "optimistic-lock-conflict",
                        "Conflicto de concurrencia",
                        "El registro fue modificado simultaneamente por otro usuario. Recarga e intenta de nuevo."
                ));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleDataIntegrity(DataIntegrityViolationException ex) {
        String raw = ex.getMostSpecificCause() != null ? ex.getMostSpecificCause().getMessage() : ex.getMessage();
        if (raw != null && raw.contains("uq_bookings_provider_active_slot")) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiResponse.problem(
                            HttpStatus.CONFLICT,
                            "schedule-slot-conflict",
                            "Horario no disponible",
                            "El prestador ya tiene una visita agendada en esa fecha y hora. Elige otro horario."
                    ));
        }
        log.warn("Violacion de integridad de datos: {}", raw);
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiResponse.problem(
                        HttpStatus.CONFLICT,
                        "data-integrity-violation",
                        "Conflicto de integridad de datos",
                        "La operacion entra en conflicto con el estado actual de los datos."
                ));
    }

    @ExceptionHandler(PaymentException.class)
    public ResponseEntity<ApiResponse<Void>> handlePayment(PaymentException ex) {
        return ResponseEntity.status(HttpStatus.PAYMENT_REQUIRED)
                .body(ApiResponse.problem(HttpStatus.PAYMENT_REQUIRED, "payment-failed", "Pago rechazado", ex.getMessage()));
    }

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusiness(BusinessException ex) {
        return ResponseEntity.badRequest()
                .body(ApiResponse.problem(HttpStatus.BAD_REQUEST, "business-rule-violation", "Regla de negocio incumplida", ex.getMessage()));
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ApiResponse<Void>> handleBadCreds(BadCredentialsException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ApiResponse.problem(HttpStatus.UNAUTHORIZED, "invalid-credentials", "No autorizado", "Credenciales invalidas"));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Void>> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ApiResponse.problem(HttpStatus.FORBIDDEN, "access-denied", "Acceso denegado", "Acceso denegado"));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiResponse<Void>> handleIllegalArg(IllegalArgumentException ex) {
        return ResponseEntity.badRequest()
                .body(ApiResponse.problem(HttpStatus.BAD_REQUEST, "illegal-argument", "Argumento invalido", ex.getMessage()));
    }

    // Catch-all: no se expone el mensaje real de la excepcion al cliente para no filtrar
    // detalles internos (stack traces, nombres de clases, etc.); solo se registra en el log.
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleGeneric(Exception ex) {
        log.error("Error no controlado", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.problem(
                        HttpStatus.INTERNAL_SERVER_ERROR,
                        "internal-server-error",
                        "Error interno del servidor",
                        "Ocurrio un error inesperado. Intenta de nuevo mas tarde."
                ));
    }
}
