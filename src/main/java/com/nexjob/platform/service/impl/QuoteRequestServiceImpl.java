package com.nexjob.platform.service.impl;

import com.nexjob.platform.dto.request.QuoteRequestCreateRequest;
import com.nexjob.platform.dto.request.QuoteSubmitRequest;
import com.nexjob.platform.dto.response.BookingDetailResponse;
import com.nexjob.platform.dto.response.ProviderQuoteRequestDetailResponse;
import com.nexjob.platform.dto.response.ProviderQuoteRequestSummaryResponse;
import com.nexjob.platform.dto.response.QuoteRequestDetailResponse;
import com.nexjob.platform.dto.response.QuoteRequestRecipientResponse;
import com.nexjob.platform.dto.response.QuoteRequestSummaryResponse;
import com.nexjob.platform.dto.response.QuoteResponse;
import com.nexjob.platform.entity.Booking;
import com.nexjob.platform.entity.BookingStatusHistory;
import com.nexjob.platform.entity.Category;
import com.nexjob.platform.entity.ProviderProfile;
import com.nexjob.platform.entity.Quote;
import com.nexjob.platform.entity.QuoteRequest;
import com.nexjob.platform.entity.QuoteRequestRecipient;
import com.nexjob.platform.entity.ServiceOffering;
import com.nexjob.platform.entity.User;
import com.nexjob.platform.enums.BookingStatus;
import com.nexjob.platform.enums.QuoteRequestStatus;
import com.nexjob.platform.enums.QuoteStatus;
import com.nexjob.platform.exception.BusinessException;
import com.nexjob.platform.exception.ResourceNotFoundException;
import com.nexjob.platform.mapper.BookingMapper;
import com.nexjob.platform.mapper.QuoteMapper;
import com.nexjob.platform.repository.BookingRepository;
import com.nexjob.platform.repository.BookingStatusHistoryRepository;
import com.nexjob.platform.repository.CategoryRepository;
import com.nexjob.platform.repository.ProviderProfileRepository;
import com.nexjob.platform.repository.ProviderTimeOffRepository;
import com.nexjob.platform.repository.QuoteRepository;
import com.nexjob.platform.repository.QuoteRequestRecipientRepository;
import com.nexjob.platform.repository.QuoteRequestRepository;
import com.nexjob.platform.repository.ServiceOfferingRepository;
import com.nexjob.platform.security.SecurityUtils;
import com.nexjob.platform.service.FileStorageService;
import com.nexjob.platform.service.NotificationService;
import com.nexjob.platform.service.PostalCodeLookupService;
import com.nexjob.platform.service.ProviderSpecifications;
import com.nexjob.platform.service.QuoteRequestService;
import com.nexjob.platform.util.AfterCommitRunner;
import com.nexjob.platform.util.GeoUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class QuoteRequestServiceImpl implements QuoteRequestService {

    private static final int MAX_RECIPIENTS = 5;
    // Un prestador fuera de este radio no puede trasladarse de forma razonable, asi que
    // nunca se le notifica aunque eso signifique juntar menos de MAX_RECIPIENTS (o ninguno).
    private static final double RADIUS_KM = 50;
    private static final BigDecimal MIN_QUOTE_PRICE = new BigDecimal("0.01");
    private static final BigDecimal MAX_QUOTE_PRICE = new BigDecimal("9999999.99");

    private final QuoteRequestRepository quoteRequestRepository;
    private final QuoteRequestRecipientRepository recipientRepository;
    private final QuoteRepository quoteRepository;
    private final ProviderProfileRepository providerProfileRepository;
    private final CategoryRepository categoryRepository;
    private final ServiceOfferingRepository serviceOfferingRepository;
    private final BookingRepository bookingRepository;
    private final BookingStatusHistoryRepository bookingStatusHistoryRepository;
    private final ProviderTimeOffRepository providerTimeOffRepository;
    private final FileStorageService fileStorageService;
    private final NotificationService notificationService;
    private final PostalCodeLookupService postalCodeLookupService;
    private final QuoteMapper quoteMapper;
    private final BookingMapper bookingMapper;

    // ── Cliente ──────────────────────────────────────────────────

    @Override
    @Transactional
    public QuoteRequestDetailResponse create(QuoteRequestCreateRequest request) {
        User client = currentUser();
        Category category = categoryRepository.findById(request.getCategoryId())
                .orElseThrow(() -> new ResourceNotFoundException("Categoria no encontrada: " + request.getCategoryId()));

        QuoteRequest quoteRequest = QuoteRequest.builder()
                .client(client)
                .category(category)
                .description(request.getDescription())
                .addressLine(request.getAddressLine())
                .city(request.getCity())
                .postalCode(request.getPostalCode())
                .scheduledAt(request.getScheduledAt())
                .requiresOnsiteVisit(Boolean.TRUE.equals(request.getRequiresOnsiteVisit()))
                .intakeAnswersJson(request.getIntakeAnswersJson())
                .paymentMethod(request.getPaymentMethod())
                .urgency(request.getUrgency())
                .status(QuoteRequestStatus.ABIERTA)
                .build();
        var coords = postalCodeLookupService.lookup(request.getPostalCode());
        if (coords.isPresent()) {
            quoteRequest.setLatitude(coords.get().latitude());
            quoteRequest.setLongitude(coords.get().longitude());
        }
        quoteRequest.setCreatedBy(client);
        quoteRequest = quoteRequestRepository.save(quoteRequest);

        List<ProviderProfile> chosen = selectRecipients(request.getCategoryId(), request.getCity(),
                quoteRequest.getLatitude(), quoteRequest.getLongitude());

        if (chosen.isEmpty()) {
            throw new BusinessException("No encontramos prestadores de esta categoria cerca de tu ubicacion. "
                    + "Puedes buscar y contactar directamente a alguno fuera de tu zona si asi lo decides.");
        }

        for (ProviderProfile provider : chosen) {
            recipientRepository.save(QuoteRequestRecipient.builder()
                    .quoteRequest(quoteRequest).provider(provider).declined(false)
                    .build());
        }

        QuoteRequest savedQr = quoteRequest;
        String qrTitle = Boolean.TRUE.equals(savedQr.getRequiresOnsiteVisit())
                ? "Nueva solicitud de cotizacion (requiere visita en sitio)"
                : "Nueva solicitud de cotizacion";
        for (ProviderProfile provider : chosen) {
            notificationService.notify(provider.getUser(), null, "QUOTE_REQUEST_CREATED",
                    qrTitle,
                    "Un cliente solicita \"" + category.getName() + "\" en " + savedQr.getCity() + ": " + truncate(request.getDescription()),
                    "/prestador/cotizaciones/" + savedQr.getId());
        }

        return buildDetail(quoteRequest);
    }

    /**
     * Elige a los prestadores de la categoria que recibiran la solicitud, sin importar
     * de otros estados: si un prestador no puede trasladarse hasta el cliente, no tiene
     * sentido notificarlo. Si el cliente dio un codigo postal valido (y por lo tanto tenemos
     * su lat/lng), se filtra estrictamente a los que estan dentro de RADIUS_KM (distancia
     * real, Haversine) y se ordena por cercania; puede devolver menos de MAX_RECIPIENTS, o
     * ninguno, si no hay suficientes prestadores cerca. Sin coordenadas (no dio codigo postal
     * o no se encontro en el catalogo), se cae a coincidencia de texto en la ciudad.
     */
    private List<ProviderProfile> selectRecipients(Long categoryId, String city, BigDecimal lat, BigDecimal lng) {
        return selectCandidateProviders(categoryId, city, lat, lng, Set.of(), MAX_RECIPIENTS);
    }

    private List<ProviderProfile> selectCandidateProviders(
            Long categoryId, String city, BigDecimal lat, BigDecimal lng, Set<Long> excludedProviderIds, int limit) {
        Sort recomendados = Sort.by(Sort.Direction.DESC, "isVerified")
                .and(Sort.by(Sort.Direction.DESC, "averageRating"))
                .and(Sort.by(Sort.Direction.DESC, "totalReviews"))
                .and(Sort.by(Sort.Direction.ASC, "id"));
        Specification<ProviderProfile> categorySpec = ProviderSpecifications.search(
                categoryId, null, null, null, null, null, null, null, null, null, null, null);

        if (lat != null && lng != null) {
            double clientLat = lat.doubleValue();
            double clientLng = lng.doubleValue();

            record Ranked(ProviderProfile provider, double distanceKm) {
            }

            Specification<ProviderProfile> geoSpec = categorySpec.and(
                    ProviderSpecifications.withinBoundingBox(GeoUtils.boundingBox(clientLat, clientLng, RADIUS_KM)));

            return providerProfileRepository.findAll(geoSpec).stream()
                    .filter(p -> p.getId() == null || !excludedProviderIds.contains(p.getId()))
                    .filter(p -> p.getLatitude() != null && p.getLongitude() != null)
                    .map(p -> new Ranked(p, GeoUtils.distanceKm(clientLat, clientLng,
                            p.getLatitude().doubleValue(), p.getLongitude().doubleValue())))
                    .filter(r -> r.distanceKm() <= RADIUS_KM)
                    .sorted(Comparator.comparingDouble(Ranked::distanceKm))
                    .map(Ranked::provider)
                    .limit(limit)
                    .toList();
        }

        Specification<ProviderProfile> citySpec = ProviderSpecifications.search(
                categoryId, null, city, null, null, null, null, null, null, null, null, null);
        return providerProfileRepository.findAll(citySpec, PageRequest.of(0, limit + excludedProviderIds.size(), recomendados))
                .getContent().stream()
                .filter(p -> p.getId() == null || !excludedProviderIds.contains(p.getId()))
                .limit(limit)
                .toList();
    }

    @Override
    @Transactional
    public QuoteRequestDetailResponse uploadReferenceImage(Long id, MultipartFile file) {
        QuoteRequest quoteRequest = findOwnedByClient(id);
        quoteRequest.setReferenceImageUrl(fileStorageService.store(file, "bookings"));
        quoteRequest.setUpdatedBy(currentUser());
        quoteRequest = quoteRequestRepository.save(quoteRequest);
        return buildDetail(quoteRequest);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<QuoteRequestSummaryResponse> getMine(Pageable pageable) {
        return quoteRequestRepository.findByClient_IdOrderByCreatedAtDesc(currentUser().getId(), pageable)
                .map(qr -> quoteMapper.toSummary(qr,
                        recipientRepository.findByQuoteRequest_IdOrderByCreatedAtAsc(qr.getId()).size(),
                        quoteRepository.findByQuoteRequest_IdOrderByPriceAsc(qr.getId()).size()));
    }

    @Override
    @Transactional(readOnly = true)
    public QuoteRequestDetailResponse getMineDetail(Long id) {
        return buildDetail(findOwnedByClient(id));
    }

    @Override
    @Transactional
    public QuoteRequestDetailResponse cancel(Long id) {
        QuoteRequest quoteRequest = findOwnedByClient(id);
        if (quoteRequest.getStatus() != QuoteRequestStatus.ABIERTA) {
            throw new BusinessException("Esta solicitud ya no se puede cancelar");
        }
        quoteRequest.setStatus(QuoteRequestStatus.EXPIRADA);
        quoteRequest.setUpdatedBy(currentUser());
        quoteRequestRepository.save(quoteRequest);

        List<QuoteRequestRecipient> recipients = recipientRepository.findByQuoteRequest_IdOrderByCreatedAtAsc(id);
        for (QuoteRequestRecipient rec : recipients) {
            if (!Boolean.TRUE.equals(rec.getDeclined()) && rec.getProvider() != null && rec.getProvider().getUser() != null) {
                notificationService.notify(
                        rec.getProvider().getUser(),
                        null,
                        "QUOTE_REQUEST_CANCELLED",
                        "Solicitud de cotizacion cancelada",
                        "El cliente cancelo la solicitud de \"" + quoteRequest.getCategory().getName() + "\" en " + quoteRequest.getCity(),
                        "/prestador/cotizaciones/" + id
                );
            }
        }
        return buildDetail(quoteRequest);
    }

    @Override
    @Transactional
    public BookingDetailResponse choose(Long id, Long quoteId) {
        QuoteRequest quoteRequest = findOwnedByClient(id);
        if (quoteRequest.getStatus() != QuoteRequestStatus.ABIERTA) {
            throw new BusinessException("Esta solicitud ya no esta abierta");
        }
        Quote chosen = quoteRepository.findByIdAndQuoteRequest_Id(quoteId, id)
                .orElseThrow(() -> new ResourceNotFoundException("Cotizacion no encontrada: " + quoteId));
        if (chosen.getStatus() != QuoteStatus.ENVIADA) {
            throw new BusinessException("Esta cotizacion ya no esta disponible");
        }

        ProviderProfile provider = chosen.getProvider();
        LocalDateTime requestedStart = chosen.getAvailableAt();
        LocalDateTime computedEndAt = BookingServiceImpl.computeScheduledEndAt(
                chosen.getServiceOffering(),
                requestedStart,
                Boolean.TRUE.equals(quoteRequest.getRequiresOnsiteVisit()));

        if (bookingRepository.existsByProvider_IdAndScheduledAtAndStatusNotIn(
                provider.getId(), requestedStart, BookingStatus.SLOT_RELEASED)) {
            throw new BusinessException("El prestador ya tiene una visita agendada en ese horario. Pidele que actualice su disponibilidad.");
        }

        List<Booking> nearbyBookings = bookingRepository.findByProvider_IdAndScheduledAtBetweenAndStatusNotInOrderByScheduledAtAsc(
                provider.getId(),
                requestedStart.minusDays(1),
                computedEndAt.plusDays(1),
                BookingStatus.SLOT_RELEASED
        );
        if (nearbyBookings != null) {
            for (Booking existing : nearbyBookings) {
                if (existing.getScheduledAt() == null) continue;
                LocalDateTime existingStart = existing.getScheduledAt();
                LocalDateTime existingEnd = existing.getScheduledEndAt() != null
                        ? existing.getScheduledEndAt()
                        : existingStart.plusMinutes(120);
                if (existingStart.isBefore(computedEndAt) && existingEnd.isAfter(requestedStart)) {
                    throw new BusinessException("El horario ofrecido por el prestador ahora se traslapa con otro servicio en su agenda ("
                            + existingStart.toLocalTime() + " a " + existingEnd.toLocalTime() + ").");
                }
            }
        }

        if (providerTimeOffRepository != null
                && providerTimeOffRepository.existsByProvider_IdAndStartAtLessThanAndEndAtGreaterThan(
                        provider.getId(), computedEndAt, requestedStart)) {
            throw new BusinessException("El prestador tiene bloqueado ese horario en su agenda.");
        }

        Booking booking = Booking.builder()
                .folio(generateFolio())
                .client(quoteRequest.getClient())
                .provider(provider)
                .service(chosen.getServiceOffering())
                .agreedPrice(chosen.getPrice())
                .quoteTotal(chosen.getPrice())
                .quoteNote(chosen.getNote())
                .quoteSentAt(chosen.getCreatedAt())
                .description(quoteRequest.getDescription())
                .addressLine(quoteRequest.getAddressLine())
                .city(quoteRequest.getCity())
                .requiresOnsiteVisit(Boolean.TRUE.equals(quoteRequest.getRequiresOnsiteVisit()))
                .onsiteVisitProposedBy(Boolean.TRUE.equals(quoteRequest.getRequiresOnsiteVisit()) ? "CLIENT" : null)
                .intakeAnswersJson(quoteRequest.getIntakeAnswersJson())
                .referenceImageUrl(quoteRequest.getReferenceImageUrl())
                .scheduledAt(requestedStart)
                .scheduledEndAt(computedEndAt)
                .status(BookingStatus.SOLICITADO)
                .paymentMethod(quoteRequest.getPaymentMethod())
                .urgency(quoteRequest.getUrgency())
                .build();
        booking.setCreatedBy(quoteRequest.getClient());
        booking = bookingRepository.save(booking);

        BookingStatusHistory history = bookingStatusHistoryRepository.save(BookingStatusHistory.builder()
                .booking(booking).previousStatus(null).newStatus(BookingStatus.SOLICITADO)
                .changedBy(quoteRequest.getClient()).note("Contratacion creada al elegir una cotizacion (folio solicitud #" + quoteRequest.getId() + ")")
                .build());

        chosen.setStatus(QuoteStatus.ELEGIDA);
        quoteRepository.save(chosen);

        List<Quote> discardedQuotes = quoteRepository.findByQuoteRequest_IdAndStatus(id, QuoteStatus.ENVIADA);
        for (Quote other : discardedQuotes) {
            other.setStatus(QuoteStatus.DESCARTADA);
            quoteRepository.save(other);
        }

        quoteRequest.setStatus(QuoteRequestStatus.CERRADA);
        quoteRequest.setResultingBooking(booking);
        quoteRequest.setUpdatedBy(currentUser());
        quoteRequestRepository.save(quoteRequest);

        Booking savedBooking = booking;
        for (Quote other : discardedQuotes) {
            notificationService.notify(other.getProvider().getUser(), savedBooking, "QUOTE_DISCARDED",
                    "El cliente eligio a otro prestador",
                    "Tu cotizacion para \"" + quoteRequest.getCategory().getName() + "\" no fue seleccionada esta vez",
                    "/prestador/cotizaciones/" + id);
        }
        notificationService.notify(provider.getUser(), savedBooking, "QUOTE_CHOSEN",
                "¡Tu cotizacion fue elegida!",
                "El cliente eligio tu cotizacion (folio " + savedBooking.getFolio() + "). Revisa la nueva contratacion.",
                "/prestador/contrataciones/" + savedBooking.getId());

        return bookingMapper.toDetail(booking, List.of(), List.of(history), null, null);
    }

    // ── Prestador ────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public Page<ProviderQuoteRequestSummaryResponse> getProviderInbox(Pageable pageable) {
        Long providerId = myProvider().getId();
        return recipientRepository.findByProvider_IdOrderByCreatedAtDesc(providerId, pageable)
                .map(r -> {
                    Quote quote = quoteRepository.findByQuoteRequest_IdAndProvider_Id(r.getQuoteRequest().getId(), providerId).orElse(null);
                    String myStatus = myStatusFor(r, quote);
                    return quoteMapper.toProviderSummary(r.getQuoteRequest(), myStatus);
                });
    }

    /**
     * Estado del prestador sobre una solicitud, para su bandeja: distingue "cotizaste, esperando"
     * de "te eligieron" (debe dar seguimiento en el tablero, ya no en esta cotizacion) y de
     * "no fue elegida" (el cliente eligio a otro prestador).
     */
    private String myStatusFor(QuoteRequestRecipient recipient, Quote quote) {
        if (Boolean.TRUE.equals(recipient.getDeclined())) {
            return "DESCARTADO";
        }
        if (quote == null) {
            return "PENDIENTE";
        }
        return switch (quote.getStatus()) {
            case ELEGIDA -> "ELEGIDA";
            case DESCARTADA -> "NO_ELEGIDA";
            case ENVIADA -> "COTIZO";
        };
    }

    @Override
    @Transactional(readOnly = true)
    public ProviderQuoteRequestDetailResponse getProviderDetail(Long id) {
        Long providerId = myProvider().getId();
        QuoteRequestRecipient recipient = findRecipient(id, providerId);
        Quote myQuote = quoteRepository.findByQuoteRequest_IdAndProvider_Id(id, providerId).orElse(null);
        return quoteMapper.toProviderDetail(recipient.getQuoteRequest(), recipient.getDeclined(),
                myQuote == null ? null : quoteMapper.toQuoteResponse(myQuote));
    }

    @Override
    @Transactional
    public ProviderQuoteRequestDetailResponse submitQuote(Long id, QuoteSubmitRequest request) {
        ProviderProfile provider = myProvider();
        QuoteRequestRecipient recipient = findRecipient(id, provider.getId());
        QuoteRequest quoteRequest = recipient.getQuoteRequest();

        if (quoteRequest.getStatus() != QuoteRequestStatus.ABIERTA) {
            throw new BusinessException("Esta solicitud ya no esta abierta");
        }
        if (Boolean.TRUE.equals(recipient.getDeclined())) {
            throw new BusinessException("Ya descartaste esta solicitud");
        }
        if (quoteRepository.findByQuoteRequest_IdAndProvider_Id(id, provider.getId()).isPresent()) {
            throw new BusinessException("Ya enviaste una cotizacion para esta solicitud");
        }

        BigDecimal price = request.getPrice();
        if (price == null) {
            throw new BusinessException("El precio de la cotizacion es obligatorio");
        }
        if (price.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException("El precio de la cotizacion no puede ser negativo");
        }
        if (price.compareTo(MIN_QUOTE_PRICE) < 0) {
            throw new BusinessException("El precio de la cotizacion debe ser mayor a $0.00 MXN");
        }
        if (price.compareTo(MAX_QUOTE_PRICE) > 0) {
            throw new BusinessException("El precio de la cotizacion excede el limite permitido ($9,999,999.99 MXN)");
        }
        if (price.stripTrailingZeros().scale() > 2) {
            throw new BusinessException("El precio de la cotizacion solo permite hasta 2 decimales");
        }
        BigDecimal normalizedPrice = price.setScale(2, RoundingMode.HALF_UP);

        ServiceOffering service = serviceOfferingRepository.findByIdAndProvider_Id(request.getServiceOfferingId(), provider.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Servicio no encontrado: " + request.getServiceOfferingId()));
        if (!service.getCategory().getId().equals(quoteRequest.getCategory().getId())) {
            throw new BusinessException("El servicio elegido no pertenece a la categoria de la solicitud");
        }

        Quote quote = quoteRepository.save(Quote.builder()
                .quoteRequest(quoteRequest).provider(provider).serviceOffering(service)
                .price(normalizedPrice).availableAt(request.getAvailableAt()).note(request.getNote())
                .includesMaterials(request.getIncludesMaterials() == null ? Boolean.TRUE : request.getIncludesMaterials())
                .status(QuoteStatus.ENVIADA)
                .build());

        notificationService.notify(
                quoteRequest.getClient(), null, "QUOTE_RECEIVED",
                "Nueva cotizacion recibida",
                provider.getBusinessName() + " te envio una cotizacion de " + normalizedPrice,
                "/cotizaciones/" + id);

        return quoteMapper.toProviderDetail(quoteRequest, false, quoteMapper.toQuoteResponse(quote));
    }

    @Override
    @Transactional
    public ProviderQuoteRequestDetailResponse decline(Long id) {
        ProviderProfile provider = myProvider();
        QuoteRequestRecipient recipient = findRecipient(id, provider.getId());
        if (quoteRepository.findByQuoteRequest_IdAndProvider_Id(id, provider.getId()).isPresent()) {
            throw new BusinessException("Ya enviaste una cotizacion, no puedes descartar esta solicitud");
        }
        recipient.setDeclined(true);
        recipientRepository.save(recipient);

        QuoteRequest quoteRequest = recipient.getQuoteRequest();
        if (quoteRequest.getStatus() == QuoteRequestStatus.ABIERTA) {
            replenishDeclinedRecipient(quoteRequest);
        }

        return quoteMapper.toProviderDetail(quoteRequest, true, null);
    }

    /**
     * Relevo automatico (Auto-Replenish): cuando uno de los prestadores invitados declina la
     * solicitud abierta, busca al siguiente prestador mejor calificado dentro del radio de 50 km
     * que aun no haya sido invitado y le envia la solicitud para mantener hasta MAX_RECIPIENTS.
     */
    private void replenishDeclinedRecipient(QuoteRequest quoteRequest) {
        List<QuoteRequestRecipient> existing = recipientRepository.findByQuoteRequest_IdOrderByCreatedAtAsc(quoteRequest.getId());
        Set<Long> alreadyInvitedIds = existing.stream()
                .map(r -> r.getProvider().getId())
                .collect(Collectors.toSet());

        List<ProviderProfile> replacements = selectCandidateProviders(
                quoteRequest.getCategory().getId(),
                quoteRequest.getCity(),
                quoteRequest.getLatitude(),
                quoteRequest.getLongitude(),
                alreadyInvitedIds,
                1
        );

        for (ProviderProfile nextProvider : replacements) {
            recipientRepository.save(QuoteRequestRecipient.builder()
                    .quoteRequest(quoteRequest)
                    .provider(nextProvider)
                    .declined(false)
                    .build());

            String qrTitle = Boolean.TRUE.equals(quoteRequest.getRequiresOnsiteVisit())
                    ? "Nueva solicitud de cotizacion (requiere visita en sitio)"
                    : "Nueva solicitud de cotizacion";
            notificationService.notify(
                    nextProvider.getUser(),
                    null,
                    "QUOTE_REQUEST_CREATED",
                    qrTitle,
                    "Un cliente solicita \"" + quoteRequest.getCategory().getName() + "\" en "
                            + quoteRequest.getCity() + ": " + truncate(quoteRequest.getDescription()),
                    "/prestador/cotizaciones/" + quoteRequest.getId());
        }
    }

    // ── Helpers ──────────────────────────────────────────────────

    private QuoteRequestDetailResponse buildDetail(QuoteRequest qr) {
        List<QuoteRequestRecipient> recipients = recipientRepository.findByQuoteRequest_IdOrderByCreatedAtAsc(qr.getId());
        List<Quote> quotes = quoteRepository.findByQuoteRequest_IdOrderByPriceAsc(qr.getId());

        List<QuoteRequestRecipientResponse> recipientResponses = recipients.stream()
                .map(r -> {
                    boolean quoted = quotes.stream().anyMatch(q -> q.getProvider().getId().equals(r.getProvider().getId()));
                    return quoteMapper.toRecipientResponse(r, quoted);
                })
                .toList();
        List<QuoteResponse> quoteResponses = quotes.stream().map(quoteMapper::toQuoteResponse).toList();

        return quoteMapper.toDetail(qr, recipientResponses, quoteResponses);
    }

    private String truncate(String text) {
        if (text == null) return "";
        return text.length() > 120 ? text.substring(0, 120) + "..." : text;
    }

    private String generateFolio() {
        return "NJ-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private QuoteRequest findOwnedByClient(Long id) {
        return quoteRequestRepository.findByIdAndClient_Id(id, currentUser().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Solicitud de cotizacion no encontrada: " + id));
    }

    private QuoteRequestRecipient findRecipient(Long quoteRequestId, Long providerId) {
        return recipientRepository.findByQuoteRequest_IdAndProvider_Id(quoteRequestId, providerId)
                .orElseThrow(() -> new ResourceNotFoundException("Solicitud de cotizacion no encontrada: " + quoteRequestId));
    }

    private ProviderProfile myProvider() {
        return providerProfileRepository.findByUser_Id(currentUser().getId())
                .orElseThrow(() -> new ResourceNotFoundException("No tienes un perfil de prestador"));
    }

    private User currentUser() {
        User user = SecurityUtils.getCurrentUserOrNull();
        if (user == null) {
            throw new ResourceNotFoundException("No hay sesion activa");
        }
        return user;
    }
}
