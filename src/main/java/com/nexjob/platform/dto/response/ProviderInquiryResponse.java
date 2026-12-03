package com.nexjob.platform.dto.response;

import java.time.LocalDateTime;

public record ProviderInquiryResponse(
        Long id,
        Long providerId,
        String providerBusinessName,
        Long clientId,
        String clientFirstName,
        Long serviceOfferingId,
        String serviceTitle,
        String question,
        Boolean wasFiltered,
        String reply,
        LocalDateTime repliedAt,
        LocalDateTime createdAt
) {}
