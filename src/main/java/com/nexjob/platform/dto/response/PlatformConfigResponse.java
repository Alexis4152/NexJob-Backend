package com.nexjob.platform.dto.response;

import lombok.Builder;

import java.math.BigDecimal;

@Builder
public record PlatformConfigResponse(
        String platformName,
        String legalName,
        String contactEmail,
        String contactPhone,
        String logoUrl,
        String primaryColor,
        String secondaryColor,
        String welcomeMessage,
        String footerText,
        BigDecimal commissionPercent,
        BigDecimal onsiteVisitFee
) {}
