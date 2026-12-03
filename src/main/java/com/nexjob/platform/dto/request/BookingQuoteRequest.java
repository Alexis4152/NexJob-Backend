package com.nexjob.platform.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class BookingQuoteRequest {

    @NotEmpty(message = "Agrega al menos un concepto a la cotizacion")
    @Valid
    private List<BookingQuoteItemRequest> items;

    private String note;

    // Opcional: cuando el prestador estima que terminaria/entregaria el trabajo. Es solo una
    // estimacion para que el cliente decida si le sirve, no la fecha real de la visita (esa se
    // acuerda hasta que se acepta la cotizacion).
    private LocalDate estimatedDeliveryDate;

    // Opcional: fecha y hora exacta propuesta por el prestador para realizar el servicio.
    private LocalDateTime proposedScheduledAt;

    // Si hubo visita previa con cargo deducible, permite descontarlo automaticamente del total
    private Boolean applyDiagnosticFeeDiscount;
}
