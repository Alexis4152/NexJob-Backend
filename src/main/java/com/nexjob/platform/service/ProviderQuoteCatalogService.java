package com.nexjob.platform.service;

import com.nexjob.platform.dto.request.ProviderQuoteCatalogItemRequest;
import com.nexjob.platform.dto.response.ProviderQuoteCatalogBundleResponse;
import com.nexjob.platform.dto.response.ProviderQuoteCatalogItemResponse;

public interface ProviderQuoteCatalogService {

    ProviderQuoteCatalogBundleResponse getCatalogBundle(Long categoryId);

    ProviderQuoteCatalogItemResponse createPersonalItem(ProviderQuoteCatalogItemRequest request);

    void deletePersonalItem(Long itemId);
}
