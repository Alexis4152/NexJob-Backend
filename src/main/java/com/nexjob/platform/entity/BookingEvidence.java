package com.nexjob.platform.entity;

import com.nexjob.platform.enums.EvidenceStage;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/** Foto/evidencia que el prestador sube para respaldar que el servicio fue realizado. */
@Entity
@Table(name = "booking_evidences")
@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class BookingEvidence {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;

    @Column(nullable = false, length = 500)
    private String url;

    @Column(length = 500)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "stage", length = 20)
    @Builder.Default
    private EvidenceStage stage = EvidenceStage.DESPUES;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_user_id")
    private User createdBy;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;
}
