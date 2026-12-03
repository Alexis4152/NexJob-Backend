package com.nexjob.platform.dto.request;

import com.nexjob.platform.enums.BookingUrgency;
import com.nexjob.platform.enums.PaymentMethod;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Solicitud de contratacion de un servicio. Direccion, ciudad y fecha de la visita son
 * obligatorias para servicios de precio fijo/por hora, o para servicios "a cotizar" cuando el
 * cliente solicita una visita de levantamiento en sitio ({@code requiresOnsiteVisit = true}).
 */
@Data
public class BookingRequest {

    @NotNull(message = "El servicio es obligatorio")
    private Long serviceId;

    private String description;

    private String addressLine;

    private String city;

    private LocalDateTime scheduledAt;

    private Boolean requiresOnsiteVisit;

    private String intakeAnswersJson;

    @NotNull(message = "El metodo de pago es obligatorio")
    private PaymentMethod paymentMethod;

    @NotNull(message = "Indica que tan pronto necesitas el servicio")
    private BookingUrgency urgency;
}
