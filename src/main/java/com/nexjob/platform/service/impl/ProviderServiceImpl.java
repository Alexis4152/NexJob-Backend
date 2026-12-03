package com.nexjob.platform.service.impl;

import com.nexjob.platform.dto.request.KycReviewRequest;
import com.nexjob.platform.dto.request.ProviderCurpRequest;
import com.nexjob.platform.dto.request.ProviderProfileRequest;
import com.nexjob.platform.dto.request.ReviewReplyRequest;
import com.nexjob.platform.dto.response.BusyWindowResponse;
import com.nexjob.platform.dto.response.ProviderDetailResponse;
import com.nexjob.platform.dto.response.ProviderSelfResponse;
import com.nexjob.platform.dto.response.ProviderSummaryResponse;
import com.nexjob.platform.dto.response.ReviewResponse;
import com.nexjob.platform.dto.response.ServiceOfferingResponse;
import com.nexjob.platform.dto.response.VerifiedPortfolioItemResponse;
import com.nexjob.platform.entity.Booking;
import com.nexjob.platform.entity.BookingEvidence;
import com.nexjob.platform.entity.BookingStatusHistory;
import com.nexjob.platform.entity.Category;
import com.nexjob.platform.entity.ProviderProfile;
import com.nexjob.platform.entity.ProviderTimeOff;
import com.nexjob.platform.entity.Review;
import com.nexjob.platform.entity.ServiceImage;
import com.nexjob.platform.entity.ServiceOffering;
import com.nexjob.platform.entity.User;
import com.nexjob.platform.enums.BookingStatus;
import com.nexjob.platform.enums.KycDocumentType;
import com.nexjob.platform.enums.KycStatus;
import com.nexjob.platform.exception.BusinessException;
import com.nexjob.platform.exception.ResourceNotFoundException;
import com.nexjob.platform.mapper.ProviderMapper;
import com.nexjob.platform.mapper.ReviewMapper;
import com.nexjob.platform.mapper.ServiceOfferingMapper;
import com.nexjob.platform.repository.BookingEvidenceRepository;
import com.nexjob.platform.repository.BookingRepository;
import com.nexjob.platform.repository.BookingStatusHistoryRepository;
import com.nexjob.platform.repository.CategoryRepository;
import com.nexjob.platform.repository.ProviderProfileRepository;
import com.nexjob.platform.repository.ProviderTimeOffRepository;
import com.nexjob.platform.repository.ReviewRepository;
import com.nexjob.platform.repository.ServiceImageRepository;
import com.nexjob.platform.repository.ServiceOfferingRepository;
import com.nexjob.platform.security.SecurityUtils;
import com.nexjob.platform.service.FileStorageService;
import com.nexjob.platform.service.NotificationService;
import com.nexjob.platform.service.PostalCodeLookupService;
import com.nexjob.platform.service.ProviderService;
import com.nexjob.platform.service.ProviderSpecifications;
import com.nexjob.platform.util.GeoUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProviderServiceImpl implements ProviderService {

    // Umbrales del nivel "Profesional destacado" (punto 15 de la lista de mejoras del cliente).
    private static final int DESTACADO_MIN_YEARS_EXPERIENCE = 3;
    private static final int DESTACADO_MIN_REVIEWS = 5;
    private static final int DESTACADO_MIN_COMPLETED_JOBS = 10;
    private static final BigDecimal DESTACADO_MIN_RATING = BigDecimal.valueOf(4.5);

    private final ProviderProfileRepository providerProfileRepository;
    private final ProviderTimeOffRepository providerTimeOffRepository;
    private final CategoryRepository categoryRepository;
    private final ServiceOfferingRepository serviceOfferingRepository;
    private final ServiceImageRepository serviceImageRepository;
    private final ReviewRepository reviewRepository;
    private final BookingRepository bookingRepository;
    private final BookingEvidenceRepository bookingEvidenceRepository;
    private final BookingStatusHistoryRepository bookingStatusHistoryRepository;
    private final FileStorageService fileStorageService;
    private final NotificationService notificationService;
    private final PostalCodeLookupService postalCodeLookupService;
    private final ProviderMapper providerMapper;
    private final ServiceOfferingMapper serviceOfferingMapper;
    private final ReviewMapper reviewMapper;

    /** Metricas precargadas en lote para evitar consultas N+1 al paginar prestadores. */
    private record ProviderBatchMetrics(
            Map<Long, BigDecimal> fromPrices,
            Set<Long> providersWithPhotos,
            Map<Long, Long> avgResponseMinutes,
            Map<Long, Long> completedJobs
    ) {
        static ProviderBatchMetrics empty() {
            return new ProviderBatchMetrics(Map.of(), Set.of(), Map.of(), Map.of());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ProviderSummaryResponse> search(Long categoryId, String q, String city, BigDecimal minRating,
                                                 Boolean verified, Integer minExperience, BigDecimal minPrice, BigDecimal maxPrice,
                                                 Boolean hasPhotos, String availability, LocalDate date, String serviceType,
                                                 Double lat, Double lng, Double maxDistanceKm,
                                                 String sort, Pageable pageable) {
        Specification<ProviderProfile> spec = ProviderSpecifications.search(
                categoryId, q, city, minRating, verified, minExperience, minPrice, maxPrice, hasPhotos, availability, date, serviceType);

        if (lat != null && lng != null) {
            return searchByDistance(spec, lat, lng, maxDistanceKm, sort, pageable);
        }

        Pageable finalPageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), sortFor(sort));
        Page<ProviderProfile> page = providerProfileRepository.findAll(spec, finalPageable);
        ProviderBatchMetrics metrics = preloadMetrics(page.getContent().stream().map(ProviderProfile::getId).toList());

        return page.map(p -> providerMapper.toSummary(
                p,
                metrics.fromPrices().get(p.getId()),
                metrics.providersWithPhotos().contains(p.getId()),
                null,
                metrics.avgResponseMinutes().get(p.getId()),
                trustTierOf(p, metrics.completedJobs().getOrDefault(p.getId(), 0L))
        ));
    }

    private Page<ProviderSummaryResponse> searchByDistance(Specification<ProviderProfile> spec, double lat, double lng,
                                                            Double maxDistanceKm, String sort, Pageable pageable) {
        record Ranked(ProviderProfile provider, Double distanceKm) {
        }

        Comparator<Ranked> comparator;
        if ("recomendados".equalsIgnoreCase(sort)) {
            comparator = Comparator
                    .comparing((Ranked r) -> Boolean.TRUE.equals(r.provider().getIsVerified()) ? 0 : 1)
                    .thenComparing((Ranked r) -> r.provider().getAverageRating(), Comparator.reverseOrder())
                    .thenComparing((Ranked r) -> r.provider().getTotalReviews(), Comparator.reverseOrder());
        } else if ("rating".equalsIgnoreCase(sort)) {
            comparator = Comparator.comparing((Ranked r) -> r.provider().getAverageRating(), Comparator.reverseOrder());
        } else if ("name".equalsIgnoreCase(sort)) {
            comparator = Comparator.comparing(r -> r.provider().getBusinessName());
        } else {
            comparator = Comparator.comparing(r -> r.distanceKm() == null ? Double.MAX_VALUE : r.distanceKm());
        }
        comparator = comparator.thenComparing(r -> r.provider().getId());

        Specification<ProviderProfile> effectiveSpec = (maxDistanceKm != null && maxDistanceKm > 0)
                ? spec.and(ProviderSpecifications.withinBoundingBox(GeoUtils.boundingBox(lat, lng, maxDistanceKm)))
                : spec;

        List<Ranked> ranked = providerProfileRepository.findAll(effectiveSpec).stream()
                .map(p -> new Ranked(p, (p.getLatitude() != null && p.getLongitude() != null)
                        ? GeoUtils.distanceKm(lat, lng, p.getLatitude().doubleValue(), p.getLongitude().doubleValue())
                        : null))
                .filter(r -> maxDistanceKm == null || (r.distanceKm() != null && r.distanceKm() <= maxDistanceKm))
                .sorted(comparator)
                .toList();

        int total = ranked.size();
        int from = Math.min(pageable.getPageNumber() * pageable.getPageSize(), total);
        int to = Math.min(from + pageable.getPageSize(), total);

        List<Ranked> pageSlice = ranked.subList(from, to);
        ProviderBatchMetrics metrics = preloadMetrics(pageSlice.stream().map(r -> r.provider().getId()).toList());

        List<ProviderSummaryResponse> content = pageSlice.stream()
                .map(r -> {
                    ProviderProfile p = r.provider();
                    return providerMapper.toSummary(
                            p,
                            metrics.fromPrices().get(p.getId()),
                            metrics.providersWithPhotos().contains(p.getId()),
                            r.distanceKm(),
                            metrics.avgResponseMinutes().get(p.getId()),
                            trustTierOf(p, metrics.completedJobs().getOrDefault(p.getId(), 0L))
                    );
                })
                .toList();

        return new PageImpl<>(content, pageable, total);
    }

    private ProviderBatchMetrics preloadMetrics(Collection<Long> providerIds) {
        if (providerIds == null || providerIds.isEmpty()) {
            return ProviderBatchMetrics.empty();
        }

        Map<Long, BigDecimal> fromPrices = new HashMap<>();
        for (Object[] row : serviceOfferingRepository.findMinActivePricesByProviderIds(providerIds)) {
            fromPrices.put((Long) row[0], (BigDecimal) row[1]);
        }

        Set<Long> providersWithPhotos = serviceImageRepository.findProviderIdsWithActiveServicePhotos(providerIds);

        Map<Long, Long> completedJobs = new HashMap<>();
        for (Object[] row : bookingRepository.countByProviderIdsAndStatus(providerIds, BookingStatus.APROBADO)) {
            completedJobs.put((Long) row[0], (Long) row[1]);
        }

        Map<Long, List<BookingStatusHistory>> transitionsByProvider = bookingStatusHistoryRepository
                .findResponseTransitionsByProviderIds(providerIds)
                .stream()
                .collect(Collectors.groupingBy(h -> h.getBooking().getProvider().getId()));

        Map<Long, Long> avgResponseMinutes = new HashMap<>();
        transitionsByProvider.forEach((providerId, list) -> {
            List<BookingStatusHistory> recentFive = list.stream().limit(5).toList();
            if (!recentFive.isEmpty()) {
                long totalMinutes = recentFive.stream()
                        .mapToLong(h -> Duration.between(h.getBooking().getCreatedAt(), h.getChangedAt()).toMinutes())
                        .sum();
                avgResponseMinutes.put(providerId, totalMinutes / recentFive.size());
            }
        });

        return new ProviderBatchMetrics(fromPrices, providersWithPhotos, avgResponseMinutes, completedJobs);
    }

    private Sort sortFor(String sort) {
        Sort tieBreaker = Sort.by(Sort.Direction.ASC, "id");
        if ("recomendados".equalsIgnoreCase(sort)) {
            return Sort.by(Sort.Direction.DESC, "isVerified")
                    .and(Sort.by(Sort.Direction.DESC, "averageRating"))
                    .and(Sort.by(Sort.Direction.DESC, "totalReviews"))
                    .and(tieBreaker);
        } else if ("rating".equalsIgnoreCase(sort)) {
            return Sort.by(Sort.Direction.DESC, "averageRating").and(tieBreaker);
        } else if ("reviews".equalsIgnoreCase(sort)) {
            return Sort.by(Sort.Direction.DESC, "totalReviews").and(tieBreaker);
        }
        return Sort.by(Sort.Direction.ASC, "businessName").and(tieBreaker);
    }

    private Long averageResponseMinutesOf(Long providerId) {
        List<BookingStatusHistory> recent = bookingStatusHistoryRepository
                .findRecentResponseTransitions(providerId, PageRequest.of(0, 5));
        if (recent.isEmpty()) {
            return null;
        }
        long totalMinutes = recent.stream()
                .mapToLong(h -> Duration.between(h.getBooking().getCreatedAt(), h.getChangedAt()).toMinutes())
                .sum();
        return totalMinutes / recent.size();
    }

    private int completedJobsOf(Long providerId) {
        return (int) bookingRepository.countByProvider_IdAndStatus(providerId, BookingStatus.APROBADO);
    }

    private String trustTierOf(ProviderProfile p, long completedJobsCount) {
        boolean basico = Boolean.TRUE.equals(p.getEmailVerified()) && Boolean.TRUE.equals(p.getPhoneVerified());
        if (!basico) {
            return null;
        }
        if (!Boolean.TRUE.equals(p.getIsVerified())) {
            return "BASICO";
        }
        boolean destacado = p.getYearsExperience() != null && p.getYearsExperience() >= DESTACADO_MIN_YEARS_EXPERIENCE
                && p.getTotalReviews() != null && p.getTotalReviews() >= DESTACADO_MIN_REVIEWS
                && completedJobsCount >= DESTACADO_MIN_COMPLETED_JOBS
                && p.getAverageRating() != null && p.getAverageRating().compareTo(DESTACADO_MIN_RATING) >= 0;
        return destacado ? "DESTACADO" : "VERIFICADO";
    }

    @Override
    @Transactional(readOnly = true)
    public ProviderDetailResponse getPublicDetail(Long providerId) {
        ProviderProfile provider = providerProfileRepository.findByIdAndIsActiveTrue(providerId)
                .orElseThrow(() -> new ResourceNotFoundException("Prestador no encontrado: " + providerId));

        List<ServiceOffering> offerings = serviceOfferingRepository.findByProvider_IdAndIsActiveTrue(providerId);
        Map<Long, List<ServiceImage>> imagesByServiceId = offerings.isEmpty()
                ? Map.of()
                : serviceImageRepository.findByService_IdInOrderBySortOrderAsc(
                        offerings.stream().map(ServiceOffering::getId).toList())
                  .stream()
                  .collect(Collectors.groupingBy(img -> img.getService().getId()));

        List<ServiceOfferingResponse> services = offerings.stream()
                .map(s -> serviceOfferingMapper.toResponse(s, imagesByServiceId.getOrDefault(s.getId(), List.of())))
                .toList();

        List<ReviewResponse> reviews = reviewRepository
                .findByProvider_IdOrderByCreatedAtDesc(providerId, PageRequest.of(0, 10))
                .map(reviewMapper::toResponse)
                .getContent();

        int completedJobs = completedJobsOf(providerId);
        List<VerifiedPortfolioItemResponse> verifiedPortfolio = getVerifiedPortfolio(providerId, 12);

        return providerMapper.toDetail(
                provider,
                services,
                reviews,
                verifiedPortfolio,
                completedJobs,
                averageResponseMinutesOf(providerId),
                trustTierOf(provider, completedJobs)
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<VerifiedPortfolioItemResponse> getVerifiedPortfolio(Long providerId, int limit) {
        if (bookingEvidenceRepository == null) {
            return List.of();
        }
        int safeLimit = Math.max(1, Math.min(limit, 50));
        return bookingEvidenceRepository
                .findByBooking_Provider_IdAndBooking_StatusOrderByCreatedAtDesc(
                        providerId, BookingStatus.APROBADO, PageRequest.of(0, safeLimit))
                .getContent()
                .stream()
                .map(ev -> VerifiedPortfolioItemResponse.builder()
                        .evidenceId(ev.getId())
                        .bookingId(ev.getBooking() != null ? ev.getBooking().getId() : null)
                        .bookingFolio(ev.getBooking() != null ? ev.getBooking().getFolio() : null)
                        .serviceId(ev.getBooking() != null && ev.getBooking().getService() != null
                                ? ev.getBooking().getService().getId()
                                : null)
                        .serviceTitle(ev.getBooking() != null && ev.getBooking().getService() != null
                                ? ev.getBooking().getService().getTitle()
                                : "Servicio verificado")
                        .url(ev.getUrl())
                        .description(ev.getDescription())
                        .stage(ev.getStage() != null ? ev.getStage().name() : "DESPUES")
                        .completedAt(ev.getCreatedAt())
                        .build())
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<LocalDateTime> getBusySlots(Long providerId, LocalDateTime from, LocalDateTime to) {
        return bookingRepository.findByProvider_IdAndScheduledAtBetweenAndStatusNotInOrderByScheduledAtAsc(
                        providerId, from, to, BookingStatus.SLOT_RELEASED)
                .stream()
                .map(Booking::getScheduledAt)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<BusyWindowResponse> getBusyWindows(Long providerId, LocalDateTime from, LocalDateTime to) {
        List<BusyWindowResponse> windows = new ArrayList<>();

        List<Booking> bookings = bookingRepository.findByProvider_IdAndScheduledAtBetweenAndStatusNotInOrderByScheduledAtAsc(
                providerId, from, to, BookingStatus.SLOT_RELEASED);
        for (Booking b : bookings) {
            if (b.getScheduledAt() == null) continue;
            LocalDateTime start = b.getScheduledAt();
            LocalDateTime end = b.getScheduledEndAt() != null
                    ? b.getScheduledEndAt()
                    : BookingServiceImpl.computeScheduledEndAt(b.getService(), start, Boolean.TRUE.equals(b.getRequiresOnsiteVisit()));
            windows.add(BusyWindowResponse.builder()
                    .startAt(start)
                    .endAt(end)
                    .type("BOOKING")
                    .label("Servicio agendado")
                    .build());
        }

        if (providerTimeOffRepository != null) {
            List<ProviderTimeOff> timeOffs = providerTimeOffRepository
                    .findByProvider_IdAndEndAtGreaterThanEqualAndStartAtLessThanEqualOrderByStartAtAsc(providerId, from, to);
            for (ProviderTimeOff t : timeOffs) {
                windows.add(BusyWindowResponse.builder()
                        .startAt(t.getStartAt())
                        .endAt(t.getEndAt())
                        .type("TIME_OFF")
                        .label(t.getReason() != null ? t.getReason() : "Horario no disponible")
                        .build());
            }
        }

        windows.sort(Comparator.comparing(BusyWindowResponse::startAt));
        return windows;
    }

    @Override
    @Transactional(readOnly = true)
    public ProviderSelfResponse getMyProfile() {
        return providerMapper.toSelf(myProfile());
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ReviewResponse> getMyReviews(Long serviceId, Pageable pageable) {
        Long providerId = myProfile().getId();
        Page<Review> page = serviceId != null
                ? reviewRepository.findByProvider_IdAndBooking_Service_IdOrderByCreatedAtDesc(providerId, serviceId, pageable)
                : reviewRepository.findByProvider_IdOrderByCreatedAtDesc(providerId, pageable);
        return page.map(reviewMapper::toResponse);
    }

    @Override
    @Transactional
    public ReviewResponse replyToReview(Long reviewId, ReviewReplyRequest request) {
        ProviderProfile profile = myProfile();
        Review review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> new ResourceNotFoundException("Resena no encontrada: " + reviewId));
        if (review.getProvider() == null || !review.getProvider().getId().equals(profile.getId())) {
            throw new ResourceNotFoundException("Resena no encontrada: " + reviewId);
        }
        if (request == null || request.reply() == null || request.reply().isBlank()) {
            throw new BusinessException("La respuesta no puede estar vacia");
        }
        review.setProviderReply(request.reply().trim());
        review.setProviderRepliedAt(LocalDateTime.now());
        Review saved = reviewRepository.save(review);

        if (saved.getClient() != null && notificationService != null) {
            notificationService.notify(
                    saved.getClient(),
                    saved.getBooking(),
                    "REVIEW_REPLIED",
                    "El prestador respondio a tu resena",
                    profile.getBusinessName() + " respondio a la resena que dejaste en su servicio.",
                    saved.getBooking() != null ? "/mis-contrataciones/" + saved.getBooking().getId() : "/prestadores/" + profile.getId()
            );
        }

        return reviewMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public ProviderSelfResponse updateMyProfile(ProviderProfileRequest request) {
        ProviderProfile profile = myProfile();
        Set<Category> categories = new HashSet<>(categoryRepository.findAllById(request.getCategoryIds()));
        if (categories.isEmpty()) {
            throw new BusinessException("Selecciona al menos una categoria valida");
        }
        profile.setBusinessName(request.getBusinessName());
        profile.setBio(request.getBio());
        profile.setYearsExperience(request.getYearsExperience());
        profile.setCity(request.getCity());
        profile.setPostalCode(request.getPostalCode());
        profile.setServiceDays(request.getServiceDays());
        profile.setServiceHours(request.getServiceHours());
        profile.setClabe(request.getClabe() != null && !request.getClabe().isBlank() ? request.getClabe().trim() : null);
        profile.setBankName(request.getBankName() != null && !request.getBankName().isBlank() ? request.getBankName().trim() : null);
        postalCodeLookupService.lookup(request.getPostalCode()).ifPresent(coords -> {
            profile.setLatitude(coords.latitude());
            profile.setLongitude(coords.longitude());
        });
        profile.setCategories(categories);
        profile.setUpdatedBy(SecurityUtils.getCurrentUserOrNull());
        return providerMapper.toSelf(providerProfileRepository.save(profile));
    }

    @Override
    @Transactional
    public ProviderSelfResponse updateMyProfileImage(MultipartFile file) {
        ProviderProfile profile = myProfile();
        profile.setProfileImageUrl(fileStorageService.store(file, "providers"));
        return providerMapper.toSelf(providerProfileRepository.save(profile));
    }

    @Override
    @Transactional
    public ProviderSelfResponse updateMyCurp(ProviderCurpRequest request) {
        ProviderProfile profile = myProfile();
        String normalizedCurp = request.curp().trim().toUpperCase();
        profile.setCurp(normalizedCurp);
        profile.setUpdatedBy(SecurityUtils.getCurrentUserOrNull());
        return providerMapper.toSelf(providerProfileRepository.save(profile));
    }

    @Override
    @Transactional
    public ProviderSelfResponse uploadMyKycDocument(KycDocumentType documentType, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("Selecciona una imagen valida del documento");
        }
        ProviderProfile profile = myProfile();
        String url = fileStorageService.store(file, "kyc");
        switch (documentType) {
            case INE_FRENTE -> profile.setIneFrontUrl(url);
            case INE_REVERSO -> profile.setIneBackUrl(url);
            case COMPROBANTE_DOMICILIO -> profile.setAddressProofUrl(url);
        }
        profile.setUpdatedBy(SecurityUtils.getCurrentUserOrNull());
        return providerMapper.toSelf(providerProfileRepository.save(profile));
    }

    @Override
    @Transactional
    public ProviderSelfResponse submitMyKyc() {
        ProviderProfile profile = myProfile();
        if (profile.getCurp() == null || profile.getCurp().isBlank()) {
            throw new BusinessException("Debes capturar tu CURP antes de enviar tu expediente");
        }
        if (profile.getIneFrontUrl() == null || profile.getIneBackUrl() == null) {
            throw new BusinessException("Debes subir tanto el frente como el reverso de tu INE vigente");
        }
        if (profile.getAddressProofUrl() == null) {
            throw new BusinessException("Debes subir tu comprobante de domicilio (menor a 3 meses)");
        }
        profile.setKycStatus(KycStatus.EN_REVISION);
        profile.setKycRejectionReason(null);
        profile.setKycSubmittedAt(LocalDateTime.now());
        profile.setUpdatedBy(SecurityUtils.getCurrentUserOrNull());
        return providerMapper.toSelf(providerProfileRepository.save(profile));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ProviderSelfResponse> adminList(String q, Pageable pageable) {
        Page<ProviderProfile> page = providerProfileRepository.findAll(
                ProviderSpecifications.search(null, q, null, null, null, null, null, null, null, null, null, null), pageable);
        return page.map(providerMapper::toSelf);
    }

    @Override
    @Transactional
    public ProviderSelfResponse adminReviewKyc(Long providerId, KycReviewRequest request) {
        ProviderProfile profile = providerProfileRepository.findById(providerId)
                .orElseThrow(() -> new ResourceNotFoundException("Prestador no encontrado: " + providerId));

        boolean approved = Boolean.TRUE.equals(request.approved());
        if (!approved && (request.rejectionReason() == null || request.rejectionReason().isBlank())) {
            throw new BusinessException("Indica el motivo del rechazo para que el prestador pueda corregir sus documentos");
        }

        profile.setKycStatus(approved ? KycStatus.APROBADO : KycStatus.RECHAZADO);
        profile.setIsVerified(approved);
        profile.setKycRejectionReason(approved ? null : request.rejectionReason().trim());
        profile.setKycReviewedAt(LocalDateTime.now());
        profile.setUpdatedBy(SecurityUtils.getCurrentUserOrNull());
        ProviderProfile saved = providerProfileRepository.save(profile);

        if (saved.getUser() != null) {
            if (approved) {
                notificationService.notify(
                        saved.getUser(),
                        null,
                        "KYC_APROBADO",
                        "Identidad verificada",
                        "Tu expediente de identidad (INE/CURP) fue aprobado. Tu perfil y gafete digital ya cuentan con la insignia de Identidad Verificada.",
                        "/prestador/perfil"
                );
            } else {
                notificationService.notify(
                        saved.getUser(),
                        null,
                        "KYC_RECHAZADO",
                        "Observaciones en tu verificacion de identidad",
                        "Revisa tu expediente KYC: " + saved.getKycRejectionReason(),
                        "/prestador/perfil"
                );
            }
        }
        return providerMapper.toSelf(saved);
    }

    @Override
    @Transactional
    public ProviderSelfResponse adminSetVerified(Long providerId, boolean verified) {
        ProviderProfile profile = providerProfileRepository.findById(providerId)
                .orElseThrow(() -> new ResourceNotFoundException("Prestador no encontrado: " + providerId));
        profile.setIsVerified(verified);
        if (verified) {
            profile.setKycStatus(KycStatus.APROBADO);
            profile.setKycReviewedAt(LocalDateTime.now());
        }
        profile.setUpdatedBy(SecurityUtils.getCurrentUserOrNull());
        return providerMapper.toSelf(providerProfileRepository.save(profile));
    }

    @Override
    @Transactional
    public ProviderSelfResponse adminSetEmailVerified(Long providerId, boolean verified) {
        ProviderProfile profile = providerProfileRepository.findById(providerId)
                .orElseThrow(() -> new ResourceNotFoundException("Prestador no encontrado: " + providerId));
        profile.setEmailVerified(verified);
        profile.setUpdatedBy(SecurityUtils.getCurrentUserOrNull());
        return providerMapper.toSelf(providerProfileRepository.save(profile));
    }

    @Override
    @Transactional
    public ProviderSelfResponse adminSetPhoneVerified(Long providerId, boolean verified) {
        ProviderProfile profile = providerProfileRepository.findById(providerId)
                .orElseThrow(() -> new ResourceNotFoundException("Prestador no encontrado: " + providerId));
        profile.setPhoneVerified(verified);
        profile.setUpdatedBy(SecurityUtils.getCurrentUserOrNull());
        return providerMapper.toSelf(providerProfileRepository.save(profile));
    }

    @Override
    @Transactional
    public ProviderSelfResponse adminSetProfileComplete(Long providerId, boolean complete) {
        ProviderProfile profile = providerProfileRepository.findById(providerId)
                .orElseThrow(() -> new ResourceNotFoundException("Prestador no encontrado: " + providerId));
        profile.setProfileComplete(complete);
        profile.setUpdatedBy(SecurityUtils.getCurrentUserOrNull());
        return providerMapper.toSelf(providerProfileRepository.save(profile));
    }

    @Override
    @Transactional(readOnly = true)
    public Long computeAverageResponseMinutes(Long providerId) {
        return averageResponseMinutesOf(providerId);
    }

    @Override
    @Transactional(readOnly = true)
    public String computeTrustTier(Long providerId) {
        ProviderProfile provider = providerProfileRepository.findById(providerId)
                .orElseThrow(() -> new ResourceNotFoundException("Prestador no encontrado: " + providerId));
        return trustTierOf(provider, completedJobsOf(providerId));
    }

    private ProviderProfile myProfile() {
        User user = SecurityUtils.getCurrentUserOrNull();
        if (user == null) {
            throw new ResourceNotFoundException("No hay sesion activa");
        }
        return providerProfileRepository.findByUser_Id(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("No tienes un perfil de prestador"));
    }
}
