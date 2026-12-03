package com.nexjob.platform.dto.response;

import lombok.Builder;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Builder
public record PaymentResponse(
        Long id,
        String method,
        BigDecimal amount,
        BigDecimal commissionAmount,
        BigDecimal providerNetAmount,
        String payoutReference,
        String status,
        String cardLast4,
        String proofUrl,
        LocalDateTime releasedAt
) {}
