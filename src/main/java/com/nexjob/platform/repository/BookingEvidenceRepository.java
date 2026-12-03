package com.nexjob.platform.repository;

import com.nexjob.platform.entity.BookingEvidence;
import com.nexjob.platform.enums.BookingStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BookingEvidenceRepository extends JpaRepository<BookingEvidence, Long> {
    List<BookingEvidence> findByBooking_IdOrderByCreatedAtAsc(Long bookingId);

    @EntityGraph(attributePaths = {"booking", "booking.service"})
    Page<BookingEvidence> findByBooking_Provider_IdAndBooking_StatusOrderByCreatedAtDesc(
            Long providerId,
            BookingStatus status,
            Pageable pageable
    );
}
