package com.nexjob.platform.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Pregunta previa que un cliente envia a un prestador desde su ficha publica antes de generar
 * una contratacion formal. Protegida con {@code ContactLeakSanitizer} (Anti-Bypass).
 */
@Entity
@Table(name = "provider_inquiries")
@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class ProviderInquiry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "provider_profile_id", nullable = false)
    private ProviderProfile provider;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "client_id", nullable = false)
    private User client;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "service_offering_id")
    private ServiceOffering service;

    @Column(nullable = false, length = 1000)
    private String question;

    @Column(name = "was_filtered", nullable = false)
    @Builder.Default
    private Boolean wasFiltered = false;

    @Column(length = 1000)
    private String reply;

    @Column(name = "replied_at")
    private LocalDateTime repliedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    public void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
    }
}
