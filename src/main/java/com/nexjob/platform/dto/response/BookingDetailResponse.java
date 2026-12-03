package com.nexjob.platform.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class BookingDetailResponse {
    private Long id;
    private String folio;

    private Long serviceId;
    private String serviceTitle;
    private String serviceIncludesDescription;
    private String serviceExcludesDescription;
    private Long categoryId;
    private String categoryName;
    private String categorySlug;

    private Long providerId;
    private String providerBusinessName;
    private String providerFullName;
    private String providerProfileImageUrl;
    private Boolean providerVerified;
    private String providerCurpMasked;
    private String providerPhone;
    private String securityPin;
    private String securityBadgeContext;

    private Long clientId;
    private String clientFirstName;
    private String clientLastName;
    private String clientPhone;

    private BigDecimal agreedPrice;
    private String description;
    private String addressLine;
    private String city;
    private Boolean requiresOnsiteVisit;
    private String onsiteVisitProposedBy;
    private BigDecimal diagnosticVisitFee;
    private Boolean diagnosticFeeDeductible;
    private BigDecimal estimatedMinPrice;
    private BigDecimal estimatedMaxPrice;
    private String onsiteVisitNotes;
    private String onsiteVisitStatus;
    private LocalDateTime onsiteVisitProposedAt;
    private String onsiteVisitResponseNote;
    private String intakeAnswersJson;
    private String referenceImageUrl;
    private String priceType;
    private List<BookingQuoteItemResponse> quoteItems;
    private String quoteNote;
    private BigDecimal quoteTotal;
    private LocalDateTime quoteSentAt;
    private String quoteRevisionNote;
    private Integer quoteVersion;
    private LocalDate estimatedDeliveryDate;
    private LocalDateTime scheduledAt;
    private LocalDateTime scheduledEndAt;
    private LocalDateTime proposedScheduledAt;
    private LocalDateTime proposedScheduledEndAt;
    private String rescheduleReason;
    private String rescheduleStatus;
    private LocalDateTime rescheduleRequestedAt;
    private String rescheduleResponseNote;
    private BigDecimal extraChargeAmount;
    private String extraChargeReason;
    private String extraChargeStatus;
    private String status;
    private String paymentMethod;
    private String urgency;
    private String cancelledReason;
    private String disputeReason;
    private String disputeEvidenceUrl;
    private String disputeResolutionNote;
    private LocalDateTime disputedAt;
    private LocalDateTime disputeResolvedAt;
    private LocalDateTime createdAt;

    private List<BookingEvidenceResponse> evidences;
    private List<BookingStatusHistoryResponse> history;
    private PaymentResponse payment;
    private ReviewResponse review;
}
