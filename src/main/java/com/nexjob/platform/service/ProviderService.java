package com.nexjob.platform.service;

import com.nexjob.platform.dto.request.KycReviewRequest;
import com.nexjob.platform.dto.request.ProviderCurpRequest;
import com.nexjob.platform.dto.request.ProviderProfileRequest;
import com.nexjob.platform.dto.request.ReviewReplyRequest;
import com.nexjob.platform.dto.response.BusyWindowResponse;
import com.nexjob.platform.dto.response.ProviderDetailResponse;
import com.nexjob.platform.dto.response.ProviderSelfResponse;
import com.nexjob.platform.dto.response.ProviderSummaryResponse;
import com.nexjob.platform.dto.response.ReviewResponse;
import com.nexjob.platform.dto.response.VerifiedPortfolioItemResponse;
import com.nexjob.platform.enums.KycDocumentType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public interface ProviderService {

    Page<ProviderSummaryResponse> search(Long categoryId, String q, String city, BigDecimal minRating,
                                          Boolean verified, Integer minExperience, BigDecimal minPrice, BigDecimal maxPrice,
                                          Boolean hasPhotos, String availability, LocalDate date, String serviceType,
                                          Double lat, Double lng, Double maxDistanceKm,
                                          String sort, Pageable pageable);

    ProviderDetailResponse getPublicDetail(Long providerId);

    List<LocalDateTime> getBusySlots(Long providerId, LocalDateTime from, LocalDateTime to);

    List<BusyWindowResponse> getBusyWindows(Long providerId, LocalDateTime from, LocalDateTime to);

    List<VerifiedPortfolioItemResponse> getVerifiedPortfolio(Long providerId, int limit);

    ProviderSelfResponse getMyProfile();

    Page<ReviewResponse> getMyReviews(Long serviceId, Pageable pageable);

    ReviewResponse replyToReview(Long reviewId, ReviewReplyRequest request);

    ProviderSelfResponse updateMyProfile(ProviderProfileRequest request);

    ProviderSelfResponse updateMyProfileImage(MultipartFile file);

    ProviderSelfResponse updateMyCurp(ProviderCurpRequest request);

    ProviderSelfResponse uploadMyKycDocument(KycDocumentType documentType, MultipartFile file);

    ProviderSelfResponse submitMyKyc();

    Page<ProviderSelfResponse> adminList(String q, Pageable pageable);

    ProviderSelfResponse adminReviewKyc(Long providerId, KycReviewRequest request);

    ProviderSelfResponse adminSetVerified(Long providerId, boolean verified);

    ProviderSelfResponse adminSetEmailVerified(Long providerId, boolean verified);

    ProviderSelfResponse adminSetPhoneVerified(Long providerId, boolean verified);

    ProviderSelfResponse adminSetProfileComplete(Long providerId, boolean complete);

    /** Reutilizado por QuoteRequestService para no duplicar los umbrales de confianza/respuesta. */
    Long computeAverageResponseMinutes(Long providerId);

    String computeTrustTier(Long providerId);
}
