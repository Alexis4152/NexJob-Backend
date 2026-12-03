package com.nexjob.platform.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ProviderInquiryReplyRequest(
        @NotBlank(message = "Escribe tu respuesta para el cliente")
        @Size(max = 1000, message = "La respuesta no puede exceder 1000 caracteres")
        String reply
) {}
