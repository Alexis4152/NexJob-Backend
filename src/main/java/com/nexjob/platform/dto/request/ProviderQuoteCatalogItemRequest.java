package com.nexjob.platform.dto.request;

import com.nexjob.platform.enums.QuoteItemType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class ProviderQuoteCatalogItemRequest {

    private Long categoryId;

    @NotBlank(message = "El concepto o material es obligatorio")
    @Size(max = 200, message = "El concepto no puede exceder 200 caracteres")
    private String concept;

    @DecimalMin(value = "1", message = "La cantidad sugerida debe ser al menos 1")
    @DecimalMax(value = "99999.99", message = "La cantidad sugerida maxima es 99,999.99")
    @Digits(integer = 5, fraction = 2, message = "La cantidad sugerida solo permite hasta 2 decimales")
    private BigDecimal defaultQuantity = BigDecimal.ONE;

    @NotBlank(message = "La unidad es obligatoria")
    @Size(max = 40, message = "La unidad no puede exceder 40 caracteres")
    private String unit = "pieza";

    @NotNull(message = "El costo unitario es obligatorio")
    @DecimalMin(value = "0.01", message = "El costo unitario debe ser mayor a $0.00 MXN")
    @DecimalMax(value = "9999999.99", message = "El costo unitario excede el limite permitido")
    @Digits(integer = 7, fraction = 2, message = "El costo unitario solo permite hasta 2 decimales")
    private BigDecimal unitCost;

    private QuoteItemType itemType = QuoteItemType.MATERIAL;
}
