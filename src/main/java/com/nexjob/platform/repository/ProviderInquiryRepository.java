package com.nexjob.platform.repository;

import com.nexjob.platform.entity.ProviderInquiry;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProviderInquiryRepository extends JpaRepository<ProviderInquiry, Long> {

    @EntityGraph(attributePaths = {"client", "provider", "service"})
    List<ProviderInquiry> findByProvider_IdAndClient_IdOrderByCreatedAtDesc(Long providerId, Long clientId);

    @EntityGraph(attributePaths = {"client", "provider", "service"})
    List<ProviderInquiry> findByProvider_IdOrderByCreatedAtDesc(Long providerId);

    @EntityGraph(attributePaths = {"client", "provider", "service"})
    Optional<ProviderInquiry> findByIdAndProvider_Id(Long id, Long providerId);

    long countByProvider_IdAndClient_IdAndReplyIsNull(Long providerId, Long clientId);
}
