package com.nexjob.platform.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Dictamen del administrador sobre el expediente documental (KYC) de un prestador.
 */
public record KycReviewRequest(
        @NotNull(message = "Debes indicar si el expediente se aprueba o se rechaza")
        Boolean approved,

        @Size(max = 500, message = "El motivo de rechazo no puede exceder 500 caracteres")
        String rejectionReason
) {
}
