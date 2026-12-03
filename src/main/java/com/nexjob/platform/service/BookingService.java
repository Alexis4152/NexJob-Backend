package com.nexjob.platform.service;

import com.nexjob.platform.dto.request.AcceptQuoteRequest;
import com.nexjob.platform.dto.request.BookingMessageRequest;
import com.nexjob.platform.dto.request.BookingQuoteRequest;
import com.nexjob.platform.dto.request.BookingRequest;
import com.nexjob.platform.dto.request.BookingRescheduleRequest;
import com.nexjob.platform.dto.request.DisputeResolutionRequest;
import com.nexjob.platform.dto.request.ExtraChargeDecisionRequest;
import com.nexjob.platform.dto.request.ExtraChargeRequest;
import com.nexjob.platform.dto.request.OnsiteVisitDecisionRequest;
import com.nexjob.platform.dto.request.OnsiteVisitProposalRequest;
import com.nexjob.platform.dto.request.ProviderOnsiteVisitDecisionRequest;
import com.nexjob.platform.dto.request.ProviderTimeOffRequest;
import com.nexjob.platform.dto.request.QuoteRevisionRequest;
import com.nexjob.platform.dto.request.RescheduleDecisionRequest;
import com.nexjob.platform.dto.response.BookingDetailResponse;
import com.nexjob.platform.dto.response.BookingMessageResponse;
import com.nexjob.platform.dto.response.BookingSummaryResponse;
import com.nexjob.platform.dto.response.ProviderDashboardResponse;
import com.nexjob.platform.dto.response.ProviderTimeOffResponse;
import com.nexjob.platform.dto.response.ReviewResponse;
import com.nexjob.platform.enums.BookingStatus;
import com.nexjob.platform.enums.EvidenceStage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;

public interface BookingService {

    // ── Cliente ──────────────────────────────────────────────────
    BookingDetailResponse create(BookingRequest request);
    Page<BookingSummaryResponse> getMine(Pageable pageable);
    BookingDetailResponse getMineDetail(Long id);
    BookingDetailResponse uploadReferenceImage(Long id, MultipartFile file);
    BookingDetailResponse acceptQuote(Long id, AcceptQuoteRequest request);
    BookingDetailResponse rejectQuote(Long id, String reason);
    BookingDetailResponse requestQuoteRevision(Long id, QuoteRevisionRequest request);
    BookingDetailResponse respondExtraCharge(Long id, ExtraChargeDecisionRequest request);
    BookingDetailResponse respondReschedule(Long id, RescheduleDecisionRequest request);
    BookingDetailResponse respondOnsiteVisitByClient(Long id, OnsiteVisitDecisionRequest request);
    BookingDetailResponse cancel(Long id, String reason);
    BookingDetailResponse approveAndReleasePayment(Long id, String cardNumber, MultipartFile proofFile);
    BookingDetailResponse openDispute(Long id, String reason, MultipartFile evidenceFile);
    ReviewResponse addReview(Long id, Integer rating, String comment);

    // ── Chat / Mensajeria interna por contratacion ───────────────
    List<BookingMessageResponse> listMessages(Long bookingId);
    BookingMessageResponse sendMessage(Long bookingId, BookingMessageRequest request);
    BookingMessageResponse sendMessageWithImage(Long bookingId, MultipartFile file, String caption);

    // ── Prestador ────────────────────────────────────────────────
    List<BookingSummaryResponse> getProviderBoard();
    List<BookingSummaryResponse> getProviderCalendar(LocalDateTime from, LocalDateTime to);
    List<ProviderTimeOffResponse> getProviderTimeOff(LocalDateTime from, LocalDateTime to);
    ProviderTimeOffResponse createProviderTimeOff(ProviderTimeOffRequest request);
    void deleteProviderTimeOff(Long timeOffId);
    BookingDetailResponse getProviderDetail(Long id);
    BookingDetailResponse updateStatus(Long id, BookingStatus newStatus, String note);
    BookingDetailResponse submitQuote(Long id, BookingQuoteRequest request);
    BookingDetailResponse requestOnsiteVisit(Long id, OnsiteVisitProposalRequest request);
    BookingDetailResponse respondOnsiteVisitByProvider(Long id, ProviderOnsiteVisitDecisionRequest request);
    BookingDetailResponse requestExtraCharge(Long id, ExtraChargeRequest request);
    BookingDetailResponse requestReschedule(Long id, BookingRescheduleRequest request);
    BookingDetailResponse addEvidence(Long id, MultipartFile file, String description);
    BookingDetailResponse addEvidence(Long id, MultipartFile file, String description, EvidenceStage stage);
    ProviderDashboardResponse getProviderDashboard();

    // ── Admin ────────────────────────────────────────────────────
    Page<BookingSummaryResponse> adminList(BookingStatus status, String q, LocalDateTime dateFrom,
                                            LocalDateTime dateTo, Pageable pageable);
    BookingDetailResponse adminGetDetail(Long id);
    BookingDetailResponse adminResolveDispute(Long id, DisputeResolutionRequest request);
}
