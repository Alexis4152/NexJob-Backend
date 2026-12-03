package com.nexjob.platform.repository;

import com.nexjob.platform.entity.ProviderTimeOff;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ProviderTimeOffRepository extends JpaRepository<ProviderTimeOff, Long> {

    List<ProviderTimeOff> findByProvider_IdOrderByStartAtAsc(Long providerId);

    List<ProviderTimeOff> findByProvider_IdAndEndAtGreaterThanEqualAndStartAtLessThanEqualOrderByStartAtAsc(
            Long providerId, LocalDateTime from, LocalDateTime to);

    Optional<ProviderTimeOff> findByIdAndProvider_Id(Long id, Long providerId);

    boolean existsByProvider_IdAndStartAtLessThanAndEndAtGreaterThan(
            Long providerId, LocalDateTime requestedEnd, LocalDateTime requestedStart);
}
