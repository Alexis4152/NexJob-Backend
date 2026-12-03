package com.nexjob.platform.repository;

import com.nexjob.platform.entity.ProviderQuoteCatalogItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProviderQuoteCatalogItemRepository extends JpaRepository<ProviderQuoteCatalogItem, Long> {

    List<ProviderQuoteCatalogItem> findByProvider_IdOrderByCreatedAtDesc(Long providerId);

    Optional<ProviderQuoteCatalogItem> findByIdAndProvider_Id(Long id, Long providerId);
}
