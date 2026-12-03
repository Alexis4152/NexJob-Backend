package com.nexjob.platform.dto.request;

import com.nexjob.platform.enums.DeliveryMethod;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Datos que el cliente confirma al aceptar una cotizacion: como se le hace llegar el trabajo y,
 * opcionalmente, la fecha y hora exacta en que desea agendar la visita.
 */
@Data
public class AcceptQuoteRequest {

    @NotNull(message = "Indica como se te hace llegar el trabajo")
    private DeliveryMethod deliveryMethod;

    private String addressLine;

    private String city;

    private LocalDateTime scheduledAt;
}
