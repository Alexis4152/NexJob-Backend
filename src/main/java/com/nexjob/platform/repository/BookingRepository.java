package com.nexjob.platform.repository;

import com.nexjob.platform.entity.Booking;
import com.nexjob.platform.enums.BookingStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.lang.Nullable;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface BookingRepository extends JpaRepository<Booking, Long>, JpaSpecificationExecutor<Booking> {

    @Override
    @EntityGraph(attributePaths = {"client", "provider", "service"})
    Page<Booking> findAll(@Nullable Specification<Booking> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"client", "provider", "service"})
    Page<Booking> findByClient_IdOrderByCreatedAtDesc(Long clientId, Pageable pageable);

    @EntityGraph(attributePaths = {"client", "provider", "provider.user", "service", "service.category"})
    Optional<Booking> findByIdAndClient_Id(Long id, Long clientId);

    @EntityGraph(attributePaths = {"client", "provider", "provider.user", "service", "service.category"})
    Optional<Booking> findByIdAndProvider_Id(Long id, Long providerId);

    @EntityGraph(attributePaths = {"client", "provider", "service"})
    List<Booking> findByProvider_IdOrderByScheduledAtAsc(Long providerId);

    @EntityGraph(attributePaths = {"client", "provider", "service"})
    List<Booking> findByProvider_IdAndStatus(Long providerId, BookingStatus status);

    long countByStatus(BookingStatus status);
    long countByProvider_IdAndStatus(Long providerId, BookingStatus status);

    @Query("SELECT b.provider.id, COUNT(b) FROM Booking b " +
           "WHERE b.provider.id IN :providerIds AND b.status = :status " +
           "GROUP BY b.provider.id")
    List<Object[]> countByProviderIdsAndStatus(@Param("providerIds") Collection<Long> providerIds,
                                               @Param("status") BookingStatus status);

    @EntityGraph(attributePaths = {"client", "provider", "provider.user", "service"})
    List<Booking> findByStatusAndCreatedAtBefore(BookingStatus status, LocalDateTime cutoff);

    boolean existsByProvider_IdAndScheduledAtAndStatusNotIn(Long providerId, LocalDateTime scheduledAt, Collection<BookingStatus> excludedStatuses);

    @EntityGraph(attributePaths = {"client", "provider", "service"})
    List<Booking> findByProvider_IdAndScheduledAtBetweenAndStatusNotInOrderByScheduledAtAsc(
            Long providerId, LocalDateTime from, LocalDateTime to, Collection<BookingStatus> excludedStatuses);
}
