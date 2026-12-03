package com.nexjob.platform.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class PlatformConfigRequest {

    @NotBlank(message = "El nombre de la plataforma es obligatorio")
    private String platformName;

    private String legalName;
    private String contactEmail;
    private String contactPhone;

    @NotBlank(message = "El color primario es obligatorio")
    private String primaryColor;

    @NotBlank(message = "El color secundario es obligatorio")
    private String secondaryColor;

    private String welcomeMessage;
    private String footerText;

    @DecimalMin(value = "0.00", message = "La comision no puede ser negativa")
    @DecimalMax(value = "50.00", message = "La comision no puede superar el 50%")
    private BigDecimal commissionPercent;

    @DecimalMin(value = "0.00", message = "El costo de visita tecnica no puede ser negativo")
    private BigDecimal onsiteVisitFee;
}
