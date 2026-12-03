package com.nexjob.platform.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Solicitud del prestador para agendar una visita previa de levantamiento/diagnostico en el
 * domicilio del cliente antes de emitir la cotizacion definitiva (cuando la informacion o fotos
 * iniciales no bastan para cotizar en linea).
 */
@Data
public class OnsiteVisitProposalRequest {

    @NotNull(message = "Indica la fecha y hora propuesta para la visita de evaluacion")
    private LocalDateTime proposedScheduledAt;

    @DecimalMin(value = "0.00", message = "El costo de visita no puede ser negativo")
    @DecimalMax(value = "9999999.99", message = "El costo de visita excede el limite permitido")
    @Digits(integer = 7, fraction = 2, message = "El costo de visita solo permite hasta 2 decimales")
    private BigDecimal diagnosticVisitFee;

    private Boolean diagnosticFeeDeductible = true;

    @DecimalMin(value = "0.00", message = "El rango minimo estimado no puede ser negativo")
    @DecimalMax(value = "9999999.99", message = "El rango minimo estimado excede el limite permitido")
    @Digits(integer = 7, fraction = 2, message = "El rango minimo estimado solo permite hasta 2 decimales")
    private BigDecimal estimatedMinPrice;

    @DecimalMin(value = "0.00", message = "El rango maximo estimado no puede ser negativo")
    @DecimalMax(value = "9999999.99", message = "El rango maximo estimado excede el limite permitido")
    @Digits(integer = 7, fraction = 2, message = "El rango maximo estimado solo permite hasta 2 decimales")
    private BigDecimal estimatedMaxPrice;

    @Size(max = 1000, message = "La nota no puede exceder 1000 caracteres")
    private String notes;
}
