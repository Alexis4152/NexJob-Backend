package com.nexjob.platform.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ProviderInquiryCreateRequest(
        Long serviceOfferingId,

        @NotBlank(message = "Escribe tu pregunta para el prestador")
        @Size(max = 1000, message = "La pregunta no puede exceder 1000 caracteres")
        String question
) {}
