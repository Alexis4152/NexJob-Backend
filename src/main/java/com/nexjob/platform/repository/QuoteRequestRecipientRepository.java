package com.nexjob.platform.repository;

import com.nexjob.platform.entity.QuoteRequestRecipient;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface QuoteRequestRecipientRepository extends JpaRepository<QuoteRequestRecipient, Long> {

    @EntityGraph(attributePaths = {"provider"})
    List<QuoteRequestRecipient> findByQuoteRequest_IdOrderByCreatedAtAsc(Long quoteRequestId);

    @EntityGraph(attributePaths = {"provider", "quoteRequest", "quoteRequest.category"})
    Page<QuoteRequestRecipient> findByProvider_IdOrderByCreatedAtDesc(Long providerId, Pageable pageable);

    @EntityGraph(attributePaths = {"provider", "quoteRequest", "quoteRequest.category"})
    Optional<QuoteRequestRecipient> findByQuoteRequest_IdAndProvider_Id(Long quoteRequestId, Long providerId);
}
