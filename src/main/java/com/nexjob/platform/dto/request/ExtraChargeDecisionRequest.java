package com.nexjob.platform.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ExtraChargeDecisionRequest {

    @NotNull(message = "Indica si apruebas o rechazas el cargo adicional")
    private Boolean approved;

    @Size(max = 500, message = "La nota no puede exceder 500 caracteres")
    private String note;
}
