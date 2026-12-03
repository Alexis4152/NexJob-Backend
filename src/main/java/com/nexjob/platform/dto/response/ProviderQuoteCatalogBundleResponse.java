package com.nexjob.platform.dto.response;

import lombok.Builder;

import java.util.List;

@Builder
public record ProviderQuoteCatalogBundleResponse(
        List<ProviderQuoteCatalogItemResponse> personalItems,
        List<QuoteKitTemplateResponse> categoryKits,
        List<QuoteKitTemplateResponse.KitItemTemplate> suggestedConcepts
) {}
