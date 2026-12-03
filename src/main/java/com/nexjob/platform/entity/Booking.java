package com.nexjob.platform.entity;

import com.nexjob.platform.enums.BookingStatus;
import com.nexjob.platform.enums.BookingUrgency;
import com.nexjob.platform.enums.ExtraChargeStatus;
import com.nexjob.platform.enums.OnsiteVisitStatus;
import com.nexjob.platform.enums.PaymentMethod;
import com.nexjob.platform.enums.RescheduleStatus;
import jakarta.persistence.*;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Una contratacion (solicitud de servicio) entre un cliente y un prestador, atada a un
 * {@link ServiceOffering} concreto. El estado avanza a traves de {@link BookingStatus};
 * ver BookingServiceImpl.ALLOWED_TRANSITIONS para las transiciones validas.
 */
@Entity
@Table(name = "bookings")
@Getter @Setter @SuperBuilder @NoArgsConstructor
public class Booking extends AuditableEntity {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 30)
    private String folio;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "client_id", nullable = false)
    private User client;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "provider_profile_id", nullable = false)
    private ProviderProfile provider;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "service_offering_id", nullable = false)
    private ServiceOffering service;

    @Column(name = "agreed_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal agreedPrice;

    @Column(length = 1000)
    private String description;

    // Nulos para servicios "a cotizar" hasta que se acepte la cotizacion (ver
    // BookingServiceImpl.create), salvo que el cliente solicite visita de levantamiento en sitio
    // (requiresOnsiteVisit = true).
    @Column(name = "address_line", length = 255)
    private String addressLine;

    @Column(length = 100)
    private String city;

    @Column(name = "requires_onsite_visit", nullable = false)
    @Builder.Default
    private Boolean requiresOnsiteVisit = false;

    @Column(name = "onsite_visit_proposed_by", length = 20)
    private String onsiteVisitProposedBy;

    @Column(name = "diagnostic_visit_fee", precision = 12, scale = 2)
    private BigDecimal diagnosticVisitFee;

    @Column(name = "diagnostic_fee_deductible", nullable = false)
    @Builder.Default
    private Boolean diagnosticFeeDeductible = true;

    @Column(name = "estimated_min_price", precision = 12, scale = 2)
    private BigDecimal estimatedMinPrice;

    @Column(name = "estimated_max_price", precision = 12, scale = 2)
    private BigDecimal estimatedMaxPrice;

    @Column(name = "onsite_visit_notes", length = 1000)
    private String onsiteVisitNotes;

    @Enumerated(EnumType.STRING)
    @Column(name = "onsite_visit_status", nullable = false, length = 30)
    @Builder.Default
    private OnsiteVisitStatus onsiteVisitStatus = OnsiteVisitStatus.NINGUNA;

    @Column(name = "onsite_visit_proposed_at")
    private LocalDateTime onsiteVisitProposedAt;

    @Column(name = "onsite_visit_response_note", length = 500)
    private String onsiteVisitResponseNote;

    @Column(name = "intake_answers_json", columnDefinition = "TEXT")
    private String intakeAnswersJson;

    // Foto opcional que el cliente adjunta al solicitar (ej. el mueble que le gusta, la fuga
    // que tiene), para complementar la descripcion. Distinta de BookingEvidence, que sube el
    // prestador para demostrar el trabajo ya hecho.
    @Column(name = "reference_image_url", length = 500)
    private String referenceImageUrl;

    // Desglose de materiales/mano de obra que el prestador envia cuando el servicio es "a
    // cotizar" (ver ServiceOffering.priceType), ademas de la nota opcional y el total ya
    // calculado. Vacios/null hasta que el prestador cotiza (estado COTIZADO).
    @Convert(converter = BookingQuoteItemsConverter.class)
    @Column(name = "quote_items_json", columnDefinition = "TEXT")
    @Builder.Default
    private List<BookingQuoteItem> quoteItems = new ArrayList<>();

    @Column(name = "quote_note", length = 1000)
    private String quoteNote;

    @Column(name = "quote_total", precision = 12, scale = 2)
    private BigDecimal quoteTotal;

    @Column(name = "quote_sent_at")
    private LocalDateTime quoteSentAt;

    @Column(name = "quote_revision_note", length = 500)
    private String quoteRevisionNote;

    @Column(name = "quote_version", nullable = false)
    @Builder.Default
    private Integer quoteVersion = 1;

    // Estimacion del prestador de cuando terminaria/entregaria el trabajo (ver
    // BookingServiceImpl.submitQuote); no es la fecha real de la visita, esa se agenda hasta
    // que se acepta la cotizacion.
    @Column(name = "estimated_delivery_date")
    private LocalDate estimatedDeliveryDate;

    @Column(name = "scheduled_at")
    private LocalDateTime scheduledAt;

    @Column(name = "scheduled_end_at")
    private LocalDateTime scheduledEndAt;

    // Solicitud del prestador para cambiar la fecha/horario, sujeta a aprobacion del cliente.
    @Column(name = "proposed_scheduled_at")
    private LocalDateTime proposedScheduledAt;

    @Column(name = "proposed_scheduled_end_at")
    private LocalDateTime proposedScheduledEndAt;

    @Column(name = "reschedule_reason", length = 1000)
    private String rescheduleReason;

    @Enumerated(EnumType.STRING)
    @Column(name = "reschedule_status", nullable = false, length = 20)
    @Builder.Default
    private RescheduleStatus rescheduleStatus = RescheduleStatus.NINGUNO;

    @Column(name = "reschedule_requested_at")
    private LocalDateTime rescheduleRequestedAt;

    @Column(name = "reschedule_response_note", length = 500)
    private String rescheduleResponseNote;

    // Partida o cargo adicional en sitio (Change Order) que requiere autorizacion del cliente.
    @Column(name = "extra_charge_amount", precision = 12, scale = 2)
    private BigDecimal extraChargeAmount;

    @Column(name = "extra_charge_reason", length = 1000)
    private String extraChargeReason;

    @Enumerated(EnumType.STRING)
    @Column(name = "extra_charge_status", nullable = false, length = 20)
    @Builder.Default
    private ExtraChargeStatus extraChargeStatus = ExtraChargeStatus.NINGUNO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BookingStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false, length = 20)
    private PaymentMethod paymentMethod;

    // Que tan pronto necesita el cliente el servicio; util para que el prestador priorice
    // sus solicitudes (ver BookingRequest / tablero del prestador).
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BookingUrgency urgency;

    @Column(name = "cancelled_reason", length = 500)
    private String cancelledReason;

    // ── Disputa en Custodia y Mediacion del Administrador ────────
    @Column(name = "dispute_reason", length = 1000)
    private String disputeReason;

    @Column(name = "dispute_evidence_url", length = 500)
    private String disputeEvidenceUrl;

    @Column(name = "dispute_resolution_note", length = 1000)
    private String disputeResolutionNote;

    @Column(name = "disputed_at")
    private LocalDateTime disputedAt;

    @Column(name = "dispute_resolved_at")
    private LocalDateTime disputeResolvedAt;

    @Version
    @Column(nullable = false)
    @Builder.Default
    private Long version = 0L;
}
