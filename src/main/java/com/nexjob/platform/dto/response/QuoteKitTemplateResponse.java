package com.nexjob.platform.dto.response;

import lombok.Builder;

import java.math.BigDecimal;
import java.util.List;

@Builder
public record QuoteKitTemplateResponse(
        String id,
        String categorySlug,
        String name,
        String description,
        String recommendedTrigger,
        List<KitItemTemplate> items
) {
    @Builder
    public record KitItemTemplate(
            String concept,
            BigDecimal quantity,
            String unit,
            BigDecimal unitCost,
            String itemType
    ) {}
}
