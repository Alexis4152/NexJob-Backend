package com.nexjob.platform.repository;

import com.nexjob.platform.entity.BookingMessage;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BookingMessageRepository extends JpaRepository<BookingMessage, Long> {

    @EntityGraph(attributePaths = {"sender"})
    List<BookingMessage> findByBooking_IdOrderByCreatedAtAsc(Long bookingId);

    boolean existsByBooking_IdAndSenderRole(Long bookingId, String senderRole);
}
