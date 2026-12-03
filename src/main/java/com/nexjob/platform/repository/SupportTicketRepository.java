package com.nexjob.platform.repository;

import com.nexjob.platform.entity.SupportTicket;
import com.nexjob.platform.enums.TicketStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SupportTicketRepository extends JpaRepository<SupportTicket, Long> {
    @EntityGraph(attributePaths = {"booking"})
    Page<SupportTicket> findByUser_IdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    @EntityGraph(attributePaths = {"booking"})
    Page<SupportTicket> findByStatusOrderByCreatedAtDesc(TicketStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"booking"})
    Page<SupportTicket> findAllByOrderByCreatedAtDesc(Pageable pageable);

    List<SupportTicket> findByBooking_Id(Long bookingId);

    long countByStatusIn(List<TicketStatus> statuses);
}
