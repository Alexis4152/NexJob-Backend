package com.nexjob.platform.dto.response;

import lombok.Builder;

import java.math.BigDecimal;

@Builder
public record ProviderQuoteCatalogItemResponse(
        Long id,
        Long categoryId,
        String categoryName,
        String concept,
        BigDecimal defaultQuantity,
        String unit,
        BigDecimal unitCost,
        String itemType
) {}
