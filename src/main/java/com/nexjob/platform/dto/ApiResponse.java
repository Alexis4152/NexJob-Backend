package com.nexjob.platform.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

import java.net.URI;
import java.util.Map;

/**
 * Envoltura generica de las respuestas de la API con soporte dual:
 * <ul>
 *   <li>Respuestas exitosas: {@code {success: true, message, data}}.</li>
 *   <li>Respuestas de error compatibles con <b>RFC 7807 (Problem Details for HTTP APIs)</b>:
 *       incluyen {@code type, title, status, detail} ademas de {@code success: false, message, fieldErrors}
 *       para mantener compatibilidad total con los consumidores del frontend.</li>
 * </ul>
 */
@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class ApiResponse<T> {
    private boolean success;
    private String message;
    private T data;
    private Map<String, String> fieldErrors;

    // ── Campos estandar RFC 7807 (Problem Details) ───────────────────
    private URI type;
    private String title;
    private Integer status;
    private String detail;
    private URI instance;

    public ApiResponse(boolean success, String message, T data) {
        this(success, message, data, null, null, null, null, null, null);
    }

    public ApiResponse(boolean success, String message, T data, Map<String, String> fieldErrors) {
        this(success, message, data, fieldErrors, null, null, null, null, null);
    }

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, null, data);
    }

    public static <T> ApiResponse<T> ok(T data, String msg) {
        return new ApiResponse<>(true, msg, data);
    }

    public static <T> ApiResponse<T> error(String msg) {
        return problem(HttpStatus.BAD_REQUEST, "error", HttpStatus.BAD_REQUEST.getReasonPhrase(), msg, null);
    }

    public static <T> ApiResponse<T> validationError(String msg, Map<String, String> fieldErrors) {
        return problem(HttpStatus.BAD_REQUEST, "validation-error", "Error de validacion", msg, fieldErrors);
    }

    public static <T> ApiResponse<T> problem(HttpStatus httpStatus, String codeSlug, String title, String detail) {
        return problem(httpStatus, codeSlug, title, detail, null);
    }

    public static <T> ApiResponse<T> problem(HttpStatus httpStatus, String codeSlug, String title, String detail,
                                             Map<String, String> fieldErrors) {
        return ApiResponse.<T>builder()
                .success(false)
                .message(detail)
                .fieldErrors(fieldErrors)
                .type(URI.create("https://api.nexjob.mx/problems/" + codeSlug))
                .title(title)
                .status(httpStatus.value())
                .detail(detail)
                .build();
    }

    /** Convierte esta respuesta de error a un {@link ProblemDetail} nativo de Spring Framework 6 (RFC 7807). */
    public ProblemDetail toProblemDetail() {
        HttpStatus resolved = status != null ? HttpStatus.valueOf(status) : HttpStatus.BAD_REQUEST;
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(resolved, detail != null ? detail : message);
        if (type != null) pd.setType(type);
        if (title != null) pd.setTitle(title);
        if (instance != null) pd.setInstance(instance);
        pd.setProperty("success", success);
        if (message != null) pd.setProperty("message", message);
        if (fieldErrors != null && !fieldErrors.isEmpty()) {
            pd.setProperty("fieldErrors", fieldErrors);
        }
        return pd;
    }
}
