package com.nexjob.platform.dto.response;

import lombok.Builder;

import java.math.BigDecimal;

@Builder
public record BookingQuoteItemResponse(
        String concept,
        BigDecimal quantity,
        String unit,
        BigDecimal unitCost,
        BigDecimal subtotal,
        String itemType,
        Boolean includedInTotal
) {}

