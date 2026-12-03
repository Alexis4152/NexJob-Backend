package com.nexjob.platform.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Cotizacion que un prestador envia en respuesta a una QuoteRequest. */
@Data
public class QuoteSubmitRequest {

    @NotNull(message = "Elige a cual de tus servicios corresponde esta cotizacion")
    private Long serviceOfferingId;

    @NotNull(message = "El precio es obligatorio")
    @DecimalMin(value = "0.01", message = "El precio debe ser mayor a $0.00 MXN")
    @DecimalMax(value = "9999999.99", message = "El precio excede el limite permitido")
    @Digits(integer = 7, fraction = 2, message = "El precio solo permite hasta 2 decimales")
    private BigDecimal price;

    @NotNull(message = "Indica cuando podrias atenderlo")
    @Future(message = "La disponibilidad debe ser posterior a la actual")
    private LocalDateTime availableAt;

    @Size(max = 500, message = "La nota no puede exceder 500 caracteres")
    private String note;

    private Boolean includesMaterials;
}
