package com.nexjob.platform.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Solicitud para capturar o actualizar la CURP del prestador (formato oficial RENAPO de 18 caracteres).
 */
public record ProviderCurpRequest(
        @NotBlank(message = "La CURP es obligatoria")
        @Pattern(
                regexp = "^[A-Z]{4}\\d{6}[HM][A-Z]{5}[A-Z0-9]\\d$",
                message = "La CURP no tiene un formato oficial valido de 18 caracteres"
        )
        String curp
) {
}
