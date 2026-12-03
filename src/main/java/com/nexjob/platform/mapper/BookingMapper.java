package com.nexjob.platform.mapper;

import com.nexjob.platform.dto.response.*;
import com.nexjob.platform.entity.Booking;
import com.nexjob.platform.entity.BookingEvidence;
import com.nexjob.platform.entity.BookingMessage;
import com.nexjob.platform.entity.BookingQuoteItem;
import com.nexjob.platform.entity.BookingStatusHistory;
import com.nexjob.platform.entity.Payment;
import com.nexjob.platform.entity.Review;
import com.nexjob.platform.entity.User;
import com.nexjob.platform.enums.BookingStatus;
import com.nexjob.platform.enums.ExtraChargeStatus;
import com.nexjob.platform.enums.OnsiteVisitStatus;
import com.nexjob.platform.enums.RescheduleStatus;
import com.nexjob.platform.enums.RoleName;
import com.nexjob.platform.security.KycUrlSigner;
import com.nexjob.platform.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class BookingMapper {

    private static final String BADGE_CONTEXT_SERVICE_EXECUTION = "SERVICE_EXECUTION";
    private static final String BADGE_CONTEXT_ONSITE_VISIT = "ONSITE_VISIT";

    private static final Set<BookingStatus> ACTIVE_VISIT_STATUSES = EnumSet.of(
            BookingStatus.ACEPTADO,
            BookingStatus.EN_PROCESO,
            BookingStatus.CONCLUIDO,
            BookingStatus.EN_DISPUTA
    );

    private static final Set<BookingStatus> PHONE_VISIBLE_STATUSES = EnumSet.of(
            BookingStatus.ACEPTADO,
            BookingStatus.EN_PROCESO,
            BookingStatus.CONCLUIDO,
            BookingStatus.EN_DISPUTA,
            BookingStatus.APROBADO
    );

    private final ReviewMapper reviewMapper;

    private KycUrlSigner privateUrlSigner;

    @Autowired(required = false)
    public void setPrivateUrlSigner(KycUrlSigner privateUrlSigner) {
        this.privateUrlSigner = privateUrlSigner;
    }

    private String signPrivateUrl(String url) {
        return privateUrlSigner != null ? privateUrlSigner.signPrivateUrlIfNeeded(url) : url;
    }

    public BookingSummaryResponse toSummary(Booking b) {
        RescheduleStatus resStatus = b.getRescheduleStatus() != null
                ? b.getRescheduleStatus()
                : RescheduleStatus.NINGUNO;

        OnsiteVisitStatus visitStatus = b.getOnsiteVisitStatus() != null
                ? b.getOnsiteVisitStatus()
                : OnsiteVisitStatus.NINGUNA;
        return BookingSummaryResponse.builder()
                .id(b.getId())
                .folio(b.getFolio())
                .serviceTitle(b.getService().getTitle())
                .providerBusinessName(b.getProvider().getBusinessName())
                .clientFullName(b.getClient().getFirstName() + " " + b.getClient().getLastName())
                .agreedPrice(b.getAgreedPrice())
                .priceType(b.getService().getPriceType().name())
                .quoteTotal(b.getQuoteTotal())
                .status(b.getStatus().name())
                .urgency(b.getUrgency().name())
                .scheduledAt(b.getScheduledAt())
                .scheduledEndAt(b.getScheduledEndAt())
                .proposedScheduledAt(b.getProposedScheduledAt())
                .rescheduleStatus(resStatus.name())
                .requiresOnsiteVisit(Boolean.TRUE.equals(b.getRequiresOnsiteVisit()))
                .onsiteVisitStatus(visitStatus.name())
                .onsiteVisitProposedAt(b.getOnsiteVisitProposedAt())
                .createdAt(b.getCreatedAt())
                .build();
    }

    public BookingDetailResponse toDetail(Booking b, List<BookingEvidence> evidences,
                                           List<BookingStatusHistory> history, Payment payment, Review review) {
        var provider = b.getProvider();
        var providerUser = provider.getUser();
        String providerFullName = providerUser != null
                ? (providerUser.getFirstName() + " " + providerUser.getLastName()).trim()
                : provider.getBusinessName();

        User viewer = SecurityUtils.getCurrentUserOrNull();
        boolean isAdminViewer = viewer != null && viewer.getRole() != null && viewer.getRole().getName() == RoleName.ADMIN;
        boolean canSeePhones = isAdminViewer || PHONE_VISIBLE_STATUSES.contains(b.getStatus());

        ExtraChargeStatus extraStatus = b.getExtraChargeStatus() != null
                ? b.getExtraChargeStatus()
                : ExtraChargeStatus.NINGUNO;

        RescheduleStatus resStatus = b.getRescheduleStatus() != null
                ? b.getRescheduleStatus()
                : RescheduleStatus.NINGUNO;

        OnsiteVisitStatus visitStatus = b.getOnsiteVisitStatus() != null
                ? b.getOnsiteVisitStatus()
                : OnsiteVisitStatus.NINGUNA;

        String securityBadgeContext = resolveSecurityBadgeContext(b, visitStatus);
        boolean canSeeIdentityDetails = isAdminViewer || securityBadgeContext != null;

        return BookingDetailResponse.builder()
                .id(b.getId())
                .folio(b.getFolio())
                .serviceId(b.getService().getId())
                .serviceTitle(b.getService().getTitle())
                .serviceIncludesDescription(b.getService().getIncludesDescription())
                .serviceExcludesDescription(b.getService().getExcludesDescription())
                .categoryId(b.getService().getCategory().getId())
                .categoryName(b.getService().getCategory().getName())
                .categorySlug(b.getService().getCategory().getSlug())
                .providerId(provider.getId())
                .providerBusinessName(provider.getBusinessName())
                .providerFullName(providerFullName)
                .providerProfileImageUrl(provider.getProfileImageUrl())
                .providerVerified(provider.getIsVerified())
                .providerCurpMasked(canSeeIdentityDetails ? maskCurp(provider.getCurp()) : null)
                .providerPhone(canSeePhones && providerUser != null ? providerUser.getPhone() : null)
                .securityPin(securityBadgeContext != null ? computeVisitPin(b, securityBadgeContext) : null)
                .securityBadgeContext(securityBadgeContext)
                .clientId(b.getClient().getId())
                .clientFirstName(b.getClient().getFirstName())
                .clientLastName(b.getClient().getLastName())
                .clientPhone(canSeePhones ? b.getClient().getPhone() : null)
                .agreedPrice(b.getAgreedPrice())
                .description(b.getDescription())
                .addressLine(b.getAddressLine())
                .city(b.getCity())
                .requiresOnsiteVisit(Boolean.TRUE.equals(b.getRequiresOnsiteVisit()))
                .onsiteVisitProposedBy(b.getOnsiteVisitProposedBy())
                .diagnosticVisitFee(b.getDiagnosticVisitFee())
                .diagnosticFeeDeductible(b.getDiagnosticFeeDeductible() == null ? Boolean.TRUE : b.getDiagnosticFeeDeductible())
                .estimatedMinPrice(b.getEstimatedMinPrice())
                .estimatedMaxPrice(b.getEstimatedMaxPrice())
                .onsiteVisitNotes(b.getOnsiteVisitNotes())
                .onsiteVisitStatus(visitStatus.name())
                .onsiteVisitProposedAt(b.getOnsiteVisitProposedAt())
                .onsiteVisitResponseNote(b.getOnsiteVisitResponseNote())
                .intakeAnswersJson(b.getIntakeAnswersJson())
                .referenceImageUrl(b.getReferenceImageUrl())
                .priceType(b.getService().getPriceType().name())
                .quoteItems(b.getQuoteItems().stream().map(this::toQuoteItem).toList())
                .quoteNote(b.getQuoteNote())
                .quoteTotal(b.getQuoteTotal())
                .quoteSentAt(b.getQuoteSentAt())
                .quoteRevisionNote(b.getQuoteRevisionNote())
                .quoteVersion(b.getQuoteVersion() != null ? b.getQuoteVersion() : 1)
                .estimatedDeliveryDate(b.getEstimatedDeliveryDate())
                .scheduledAt(b.getScheduledAt())
                .scheduledEndAt(b.getScheduledEndAt())
                .proposedScheduledAt(b.getProposedScheduledAt())
                .proposedScheduledEndAt(b.getProposedScheduledEndAt())
                .rescheduleReason(b.getRescheduleReason())
                .rescheduleStatus(resStatus.name())
                .rescheduleRequestedAt(b.getRescheduleRequestedAt())
                .rescheduleResponseNote(b.getRescheduleResponseNote())
                .extraChargeAmount(b.getExtraChargeAmount())
                .extraChargeReason(b.getExtraChargeReason())
                .extraChargeStatus(extraStatus.name())
                .status(b.getStatus().name())
                .paymentMethod(b.getPaymentMethod().name())
                .urgency(b.getUrgency().name())
                .cancelledReason(b.getCancelledReason())
                .disputeReason(b.getDisputeReason())
                .disputeEvidenceUrl(signPrivateUrl(b.getDisputeEvidenceUrl()))
                .disputeResolutionNote(b.getDisputeResolutionNote())
                .disputedAt(b.getDisputedAt())
                .disputeResolvedAt(b.getDisputeResolvedAt())
                .createdAt(b.getCreatedAt())
                .evidences(evidences.stream().map(this::toEvidence).toList())
                .history(history.stream().map(this::toHistory).toList())
                .payment(payment == null ? null : toPayment(payment))
                .review(review == null ? null : reviewMapper.toResponse(review))
                .build();
    }

    public BookingMessageResponse toMessageResponse(BookingMessage m) {
        User sender = m.getSender();
        String senderName = sender != null
                ? (sender.getFirstName() + " " + sender.getLastName()).trim()
                : "Usuario";
        return new BookingMessageResponse(
                m.getId(),
                m.getBooking().getId(),
                sender != null ? sender.getId() : null,
                senderName,
                m.getSenderRole(),
                m.getContent(),
                m.getAttachmentUrl(),
                m.getWasFiltered(),
                m.getCreatedAt()
        );
    }

    /**
     * Enmascara la homoclave de la CURP (ej. {@code ABCD850101******09}) para que el cliente
     * pueda corroborar las iniciales y fecha de nacimiento contra la INE fisica en su puerta
     * sin exponer la CURP completa del prestador.
     */
    private String maskCurp(String curp) {
        if (curp == null || curp.length() < 18) {
            return null;
        }
        return curp.substring(0, 10) + "******" + curp.substring(16);
    }

    private boolean isConfirmedOnsiteVisit(Booking b, OnsiteVisitStatus visitStatus) {
        return b.getStatus() == BookingStatus.SOLICITADO
                && Boolean.TRUE.equals(b.getRequiresOnsiteVisit())
                && visitStatus == OnsiteVisitStatus.CONFIRMADA;
    }

    private String resolveSecurityBadgeContext(Booking b, OnsiteVisitStatus visitStatus) {
        if (ACTIVE_VISIT_STATUSES.contains(b.getStatus())) {
            return BADGE_CONTEXT_SERVICE_EXECUTION;
        }
        if (isConfirmedOnsiteVisit(b, visitStatus)) {
            return BADGE_CONTEXT_ONSITE_VISIT;
        }
        return null;
    }

    /**
     * Genera un PIN deterministico de 4 digitos unico para la contratacion a partir del ambito
     * (visita previa de evaluacion vs. ejecucion del servicio), ID y folio, compartido entre el
     * Gafete Digital del prestador y la vista de seguridad del cliente.
     */
    private String computeVisitPin(Booking b, String badgeContext) {
        String prefix = BADGE_CONTEXT_ONSITE_VISIT.equals(badgeContext)
                ? "NEXJOB-ONSITE-VISIT-PIN:"
                : "NEXJOB-VISIT-PIN:";
        try {
            String seed = prefix + b.getId() + ":" + b.getFolio() + ":" + b.getProvider().getId();
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(seed.getBytes(StandardCharsets.UTF_8));
            int code = ((digest[0] & 0xFF) << 24 | (digest[1] & 0xFF) << 16 | (digest[2] & 0xFF) << 8 | (digest[3] & 0xFF)) & 0x7FFFFFFF;
            return String.format("%04d", code % 10000);
        } catch (NoSuchAlgorithmException e) {
            return String.format("%04d", Math.abs((prefix + b.getFolio()).hashCode()) % 10000);
        }
    }

    private BookingQuoteItemResponse toQuoteItem(BookingQuoteItem i) {
        var type = i.getItemType() != null ? i.getItemType() : com.nexjob.platform.enums.QuoteItemType.MATERIAL;
        return BookingQuoteItemResponse.builder()
                .concept(i.getConcept())
                .quantity(i.getQuantity())
                .unit(i.getUnit())
                .unitCost(i.getUnitCost())
                .subtotal(i.getQuantity().multiply(i.getUnitCost()))
                .itemType(type.name())
                .includedInTotal(type.isIncludedInTotal())
                .build();
    }

    private BookingEvidenceResponse toEvidence(BookingEvidence e) {
        return BookingEvidenceResponse.builder()
                .id(e.getId())
                .url(e.getUrl())
                .description(e.getDescription())
                .stage(e.getStage() != null ? e.getStage().name() : "DESPUES")
                .createdAt(e.getCreatedAt())
                .build();
    }

    private BookingStatusHistoryResponse toHistory(BookingStatusHistory h) {
        return BookingStatusHistoryResponse.builder()
                .previousStatus(h.getPreviousStatus() == null ? null : h.getPreviousStatus().name())
                .newStatus(h.getNewStatus().name())
                .changedAt(h.getChangedAt())
                .note(h.getNote())
                .build();
    }

    private PaymentResponse toPayment(Payment p) {
        return PaymentResponse.builder()
                .id(p.getId())
                .method(p.getMethod().name())
                .amount(p.getAmount())
                .commissionAmount(p.getCommissionAmount())
                .providerNetAmount(p.getProviderNetAmount())
                .payoutReference(p.getPayoutReference())
                .status(p.getStatus().name())
                .cardLast4(p.getCardLast4())
                .proofUrl(signPrivateUrl(p.getProofUrl()))
                .releasedAt(p.getReleasedAt())
                .build();
    }
}
