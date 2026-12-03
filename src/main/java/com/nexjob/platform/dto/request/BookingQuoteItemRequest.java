package com.nexjob.platform.dto.request;

import com.nexjob.platform.enums.QuoteItemType;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class BookingQuoteItemRequest {

    @NotBlank(message = "El concepto es obligatorio")
    @Size(max = 200, message = "El concepto no puede exceder 200 caracteres")
    private String concept;

    @NotNull(message = "La cantidad es obligatoria")
    @DecimalMin(value = "1", message = "La cantidad minima para cada concepto es 1")
    @DecimalMax(value = "99999.99", message = "La cantidad maxima permitida es 99,999.99")
    @Digits(integer = 5, fraction = 2, message = "La cantidad solo permite hasta 2 decimales")
    private BigDecimal quantity;

    @NotBlank(message = "La unidad es obligatoria")
    @Size(max = 40, message = "La unidad no puede exceder 40 caracteres")
    private String unit;

    @DecimalMin(value = "0.00", message = "El costo unitario no puede ser negativo")
    @DecimalMax(value = "9999999.99", message = "El costo unitario excede el limite permitido")
    @Digits(integer = 7, fraction = 2, message = "El costo unitario solo permite hasta 2 decimales")
    private BigDecimal unitCost;

    // Opcional por retrocompatibilidad: por defecto MATERIAL (o MANO_DE_OBRA si unidad = servicio)
    private QuoteItemType itemType;

    @AssertTrue(message = "El costo unitario es obligatorio y debe ser mayor a $0.00 MXN para conceptos cobrados en la cotizacion")
    public boolean isUnitCostValidForItemType() {
        if (itemType == QuoteItemType.MATERIAL_CLIENTE_APORTA) {
            return unitCost == null || unitCost.compareTo(BigDecimal.ZERO) >= 0;
        }
        return unitCost != null && unitCost.compareTo(new BigDecimal("0.01")) >= 0;
    }
}

