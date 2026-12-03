package com.nexjob.platform.repository;

import com.nexjob.platform.entity.Payment;
import com.nexjob.platform.enums.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    Optional<Payment> findByBooking_Id(Long bookingId);

    List<Payment> findByBooking_Provider_IdAndStatusOrderByReleasedAtDesc(Long providerId, PaymentStatus status);

    @Query("select coalesce(sum(p.amount), 0) from Payment p where p.status = :status")
    BigDecimal sumAmountByStatus(@Param("status") PaymentStatus status);

    @Query("select coalesce(sum(p.commissionAmount), 0) from Payment p where p.status = :status")
    BigDecimal sumCommissionAmountByStatus(@Param("status") PaymentStatus status);

    @Query("select coalesce(sum(p.providerNetAmount), 0) from Payment p where p.status = :status")
    BigDecimal sumProviderNetAmountByStatus(@Param("status") PaymentStatus status);
}
