package com.nexjob.platform.dto.request;

import com.nexjob.platform.enums.DisputeResolutionOutcome;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Solicitud del Administrador para resolver una disputa en custodia sobre una contratacion.
 */
public record DisputeResolutionRequest(
        @NotNull(message = "El dictamen de resolucion es obligatorio")
        DisputeResolutionOutcome resolution,

        @NotBlank(message = "La nota del dictamen es obligatoria")
        @Size(max = 1000, message = "La nota del dictamen no puede superar los 1000 caracteres")
        String resolutionNote,

        BigDecimal adjustedAmount
) {}
