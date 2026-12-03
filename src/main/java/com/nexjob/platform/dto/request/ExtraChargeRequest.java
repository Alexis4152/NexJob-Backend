package com.nexjob.platform.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class ExtraChargeRequest {

    @NotNull(message = "El monto adicional es obligatorio")
    @DecimalMin(value = "1.00", message = "El monto adicional debe ser mayor a cero")
    private BigDecimal amount;

    @NotBlank(message = "Indica el motivo o concepto del cargo adicional")
    @Size(max = 1000, message = "El motivo no puede exceder 1000 caracteres")
    private String reason;
}
