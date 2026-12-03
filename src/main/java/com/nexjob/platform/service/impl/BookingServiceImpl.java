package com.nexjob.platform.service.impl;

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
import com.nexjob.platform.entity.*;
import com.nexjob.platform.enums.BookingStatus;
import com.nexjob.platform.enums.DeliveryMethod;
import com.nexjob.platform.enums.DisputeResolutionOutcome;
import com.nexjob.platform.enums.EvidenceStage;
import com.nexjob.platform.enums.DurationUnit;
import com.nexjob.platform.enums.ExtraChargeStatus;
import com.nexjob.platform.enums.OnsiteVisitStatus;
import com.nexjob.platform.enums.PaymentMethod;
import com.nexjob.platform.enums.PaymentStatus;
import com.nexjob.platform.enums.PriceType;
import com.nexjob.platform.enums.QuoteItemType;
import com.nexjob.platform.enums.RescheduleStatus;
import com.nexjob.platform.enums.RoleName;
import com.nexjob.platform.enums.TicketCategory;
import com.nexjob.platform.enums.TicketStatus;
import com.nexjob.platform.exception.BusinessException;
import com.nexjob.platform.exception.PaymentException;
import com.nexjob.platform.exception.ResourceNotFoundException;
import com.nexjob.platform.mapper.BookingMapper;
import com.nexjob.platform.mapper.ReviewMapper;
import com.nexjob.platform.payment.PaymentProcessor;
import com.nexjob.platform.payment.PaymentResult;
import com.nexjob.platform.repository.*;
import com.nexjob.platform.security.SecurityUtils;
import com.nexjob.platform.service.BookingService;
import com.nexjob.platform.service.BookingSpecifications;
import com.nexjob.platform.service.EmailService;
import com.nexjob.platform.service.FileStorageService;
import com.nexjob.platform.service.NotificationService;
import com.nexjob.platform.util.AfterCommitRunner;
import com.nexjob.platform.util.ContactLeakSanitizer;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BookingServiceImpl implements BookingService {

    // Transiciones que el PRESTADOR puede disparar moviendo tarjetas en el tablero Kanban.
    // CONCLUIDO -> APROBADO es exclusiva del cliente (ver approveAndReleasePayment) porque
    // implica liberar el pago, no es un simple cambio de estado administrativo.
    private static final Map<BookingStatus, Set<BookingStatus>> PROVIDER_TRANSITIONS = Map.of(
            BookingStatus.SOLICITADO, Set.of(BookingStatus.ACEPTADO, BookingStatus.RECHAZADO),
            BookingStatus.COTIZACION_ACEPTADA, Set.of(BookingStatus.ACEPTADO, BookingStatus.CANCELADO),
            BookingStatus.ACEPTADO, Set.of(BookingStatus.EN_PROCESO, BookingStatus.CANCELADO),
            BookingStatus.EN_PROCESO, Set.of(BookingStatus.CONCLUIDO, BookingStatus.CANCELADO),
            BookingStatus.CONCLUIDO, Set.of(),
            BookingStatus.EN_DISPUTA, Set.of(),
            BookingStatus.APROBADO, Set.of(),
            BookingStatus.RECHAZADO, Set.of(),
            BookingStatus.CANCELADO, Set.of()
    );

    private static final Set<BookingStatus> CLIENT_CANCELABLE = Set.of(
            BookingStatus.SOLICITADO, BookingStatus.COTIZADO, BookingStatus.COTIZACION_ACEPTADA, BookingStatus.ACEPTADO);

    // Estados previos a que el prestador confirme la orden: en ellos se activa el filtro
    // anti-fuga (Anti-Bypass) para impedir intercambio de telefonos/correos fuera de la app.
    private static final Set<BookingStatus> PRE_CONFIRMATION_STATUSES = EnumSet.of(
            BookingStatus.SOLICITADO,
            BookingStatus.COTIZADO,
            BookingStatus.COTIZACION_ACEPTADA
    );

    private static final Set<BookingStatus> CHAT_CLOSED_STATUSES = EnumSet.of(
            BookingStatus.APROBADO,
            BookingStatus.RECHAZADO,
            BookingStatus.CANCELADO
    );

    private static final Set<BookingStatus> EXTRA_CHARGE_ALLOWED_STATUSES = EnumSet.of(
            BookingStatus.ACEPTADO,
            BookingStatus.EN_PROCESO
    );

    private static final Set<BookingStatus> RESCHEDULE_ALLOWED_STATUSES = EnumSet.of(
            BookingStatus.ACEPTADO,
            BookingStatus.COTIZACION_ACEPTADA
    );

    // Ventana de tolerancia operativa (en minutos) antes de la hora programada para permitir
    // que el prestador inicie la tarea (ej. si llega 15 minutos antes al domicilio).
    public static final long EARLY_START_TOLERANCE_MINUTES = 15L;

    private static final BigDecimal MIN_QUOTE_QUANTITY = BigDecimal.ONE;
    private static final BigDecimal MAX_QUOTE_QUANTITY = new BigDecimal("99999.99");
    private static final BigDecimal MIN_BILLABLE_UNIT_COST = new BigDecimal("0.01");
    private static final BigDecimal MAX_QUOTE_PRICE = new BigDecimal("9999999.99");
    private static final BigDecimal MAX_QUOTE_TOTAL = new BigDecimal("99999999.99");

    private static final DateTimeFormatter SCHEDULE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final BookingRepository bookingRepository;
    private final BookingMessageRepository messageRepository;
    private final ServiceOfferingRepository serviceOfferingRepository;
    private final ProviderProfileRepository providerProfileRepository;
    private final ProviderTimeOffRepository providerTimeOffRepository;
    private final BookingStatusHistoryRepository historyRepository;
    private final BookingEvidenceRepository evidenceRepository;
    private final PaymentRepository paymentRepository;
    private final PlatformConfigRepository platformConfigRepository;
    private final ReviewRepository reviewRepository;
    private final SupportTicketRepository supportTicketRepository;
    private final FileStorageService fileStorageService;
    private final PaymentProcessor paymentProcessor;
    private final EmailService emailService;
    private final NotificationService notificationService;
    private final BookingMapper bookingMapper;
    private final ReviewMapper reviewMapper;

    // ── Cliente ──────────────────────────────────────────────────

    @Override
    @Transactional
    public BookingDetailResponse create(BookingRequest request) {
        User client = currentUser();
        ServiceOffering service = serviceOfferingRepository.findByIdAndIsActiveTrue(request.getServiceId())
                .orElseThrow(() -> new ResourceNotFoundException("Servicio no encontrado: " + request.getServiceId()));

        if (service.getProvider().getUser().getId().equals(client.getId())) {
            throw new BusinessException("No puedes contratar tu propio servicio");
        }

        boolean onsiteVisitRequested = service.getPriceType() == PriceType.COTIZACION
                && Boolean.TRUE.equals(request.getRequiresOnsiteVisit());

        LocalDateTime computedEndAt = null;

        // Direccion/fecha de visita aplican a servicios de precio fijo o por hora, o bien a
        // servicios "a cotizar" cuando el cliente pide una visita de levantamiento en sitio.
        if (service.getPriceType() != PriceType.COTIZACION || onsiteVisitRequested) {
            if (request.getAddressLine() == null || request.getAddressLine().isBlank()) {
                throw new BusinessException("La direccion de la visita es obligatoria");
            }
            if (request.getCity() == null || request.getCity().isBlank()) {
                throw new BusinessException("La ciudad es obligatoria");
            }
            if (request.getScheduledAt() == null) {
                throw new BusinessException("La fecha de la visita es obligatoria");
            }
            if (!request.getScheduledAt().isAfter(LocalDateTime.now())) {
                throw new BusinessException("La fecha de la visita debe ser posterior a la actual");
            }

            Long providerId = service.getProvider().getId();
            LocalDateTime requestedStart = request.getScheduledAt();
            computedEndAt = computeScheduledEndAt(service, requestedStart, onsiteVisitRequested);

            if (bookingRepository.existsByProvider_IdAndScheduledAtAndStatusNotIn(
                    providerId, requestedStart, BookingStatus.SLOT_RELEASED)) {
                throw new BusinessException("El prestador ya tiene una visita agendada en esa fecha y hora. Elige otro horario.");
            }

            // Validacion inteligente por rango de duracion [requestedStart, computedEndAt]
            List<Booking> nearbyBookings = bookingRepository.findByProvider_IdAndScheduledAtBetweenAndStatusNotInOrderByScheduledAtAsc(
                    providerId,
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
                        throw new BusinessException("El horario solicitado se traslapa con otro servicio del prestador ("
                                + existingStart.toLocalTime() + " a " + existingEnd.toLocalTime() + "). Elige otro horario.");
                    }
                }
            }

            // Validacion contra bloqueos de agenda / dias libres del prestador
            if (providerTimeOffRepository != null
                    && providerTimeOffRepository.existsByProvider_IdAndStartAtLessThanAndEndAtGreaterThan(
                            providerId, computedEndAt, requestedStart)) {
                throw new BusinessException("El prestador tiene bloqueado ese horario o dia libre en su agenda. Elige otra fecha u horario.");
            }
        }

        Booking booking = Booking.builder()
                .folio(generateFolio())
                .client(client)
                .provider(service.getProvider())
                .service(service)
                .agreedPrice(service.getPrice())
                .description(request.getDescription())
                .addressLine(request.getAddressLine())
                .city(request.getCity())
                .requiresOnsiteVisit(onsiteVisitRequested)
                .onsiteVisitProposedBy(onsiteVisitRequested ? "CLIENT" : null)
                .onsiteVisitStatus(onsiteVisitRequested ? OnsiteVisitStatus.PENDIENTE_PRESTADOR : OnsiteVisitStatus.NINGUNA)
                .onsiteVisitProposedAt(onsiteVisitRequested ? request.getScheduledAt() : null)
                .intakeAnswersJson(request.getIntakeAnswersJson())
                .scheduledAt(request.getScheduledAt())
                .scheduledEndAt(computedEndAt)
                .extraChargeStatus(ExtraChargeStatus.NINGUNO)
                .status(BookingStatus.SOLICITADO)
                .paymentMethod(request.getPaymentMethod())
                .urgency(request.getUrgency())
                .build();
        booking.setCreatedBy(client);
        booking = bookingRepository.save(booking);

        String historyNote = onsiteVisitRequested
                ? "Solicitud creada por el cliente (requiere visita de levantamiento en sitio)"
                : "Solicitud creada por el cliente";
        recordHistory(booking, null, BookingStatus.SOLICITADO, client, historyNote);

        Booking savedBooking = booking;
        String createNotifType = onsiteVisitRequested ? "BOOKING_ONSITE_VISIT_REQUESTED" : "BOOKING_CREATED";
        String createNotifTitle = onsiteVisitRequested
                ? "Nueva solicitud (requiere visita en sitio)"
                : "Nueva solicitud recibida";
        String createNotifBody = client.getFirstName() + " " + client.getLastName()
                + (onsiteVisitRequested ? " solicito visita previa de evaluacion para \"" : " solicito \"")
                + service.getTitle() + "\" (folio " + savedBooking.getFolio() + ")";
        notificationService.notify(
                service.getProvider().getUser(), savedBooking, createNotifType,
                createNotifTitle, createNotifBody,
                "/prestador/contrataciones/" + savedBooking.getId());

        return buildDetail(booking);
    }

    public static LocalDateTime computeScheduledEndAt(ServiceOffering service, LocalDateTime scheduledAt, boolean onsiteVisitOnly) {
        if (scheduledAt == null) {
            return null;
        }
        if (onsiteVisitOnly) {
            return scheduledAt.plusMinutes(60);
        }
        if (service != null && service.getEstimatedDurationValue() != null && service.getEstimatedDurationValue() > 0) {
            int val = service.getEstimatedDurationValue();
            DurationUnit unit = service.getEstimatedDurationUnit() != null
                    ? service.getEstimatedDurationUnit()
                    : DurationUnit.MINUTOS;
            return switch (unit) {
                case MINUTOS -> scheduledAt.plusMinutes(Math.max(30, val));
                case DIAS -> scheduledAt.plusHours(Math.min(8L * val, 24L * val));
                case SEMANAS -> scheduledAt.plusDays(7L * val);
                case MESES -> scheduledAt.plusDays(30L * val);
            };
        }
        return scheduledAt.plusMinutes(120);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<BookingSummaryResponse> getMine(Pageable pageable) {
        return bookingRepository.findByClient_IdOrderByCreatedAtDesc(currentUser().getId(), pageable)
                .map(bookingMapper::toSummary);
    }

    @Override
    @Transactional(readOnly = true)
    public BookingDetailResponse getMineDetail(Long id) {
        return buildDetail(findOwnedByClient(id));
    }

    @Override
    @Transactional
    public BookingDetailResponse uploadReferenceImage(Long id, MultipartFile file) {
        Booking booking = findOwnedByClient(id);
        booking.setReferenceImageUrl(fileStorageService.store(file, "bookings"));
        return buildDetail(booking);
    }

    @Override
    @Transactional
    public BookingDetailResponse cancel(Long id, String reason) {
        Booking booking = findOwnedByClient(id);
        if (!CLIENT_CANCELABLE.contains(booking.getStatus())) {
            throw new BusinessException("Ya no puedes cancelar una contratacion en estado " + booking.getStatus());
        }
        BookingStatus previous = booking.getStatus();
        booking.setStatus(BookingStatus.CANCELADO);
        booking.setCancelledReason(reason);
        booking.setUpdatedBy(currentUser());
        booking = bookingRepository.save(booking);
        recordHistory(booking, previous, BookingStatus.CANCELADO, currentUser(), reason);

        Booking savedBooking = booking;
        notificationService.notify(
                savedBooking.getProvider().getUser(), savedBooking, "BOOKING_CANCELLED",
                "Solicitud cancelada por el cliente",
                "El cliente cancelo la contratacion de \"" + savedBooking.getService().getTitle() + "\" (folio " + savedBooking.getFolio() + ")",
                "/prestador/contrataciones/" + savedBooking.getId());

        return buildDetail(booking);
    }

    @Override
    @Transactional
    public BookingDetailResponse approveAndReleasePayment(Long id, String cardNumber, MultipartFile proofFile) {
        Booking booking = findOwnedByClient(id);
        if (booking.getStatus() != BookingStatus.CONCLUIDO) {
            throw new BusinessException("La contratacion debe estar concluida para poder validarla");
        }

        PaymentSplit split = computePaymentSplit(booking.getAgreedPrice());
        Payment.PaymentBuilder paymentBuilder = Payment.builder()
                .booking(booking)
                .method(booking.getPaymentMethod())
                .amount(booking.getAgreedPrice())
                .commissionAmount(split.commissionAmount())
                .providerNetAmount(split.providerNetAmount())
                .payoutReference(split.payoutReference())
                .releasedBy(currentUser())
                .releasedAt(LocalDateTime.now());

        if (booking.getPaymentMethod() == PaymentMethod.TARJETA) {
            if (cardNumber == null || cardNumber.isBlank()) {
                throw new BusinessException("Captura el numero de tarjeta para liberar el pago");
            }
            PaymentResult result = paymentProcessor.charge(cardNumber, booking.getAgreedPrice());
            if (!result.isApproved()) {
                paymentRepository.save(paymentBuilder
                        .status(PaymentStatus.RECHAZADO)
                        .transactionId(result.getTransactionId())
                        .cardLast4(lastFour(cardNumber))
                        .build());
                throw new PaymentException(result.getMessage());
            }
            paymentRepository.save(paymentBuilder
                    .status(PaymentStatus.LIBERADO)
                    .transactionId(result.getTransactionId())
                    .cardLast4(lastFour(cardNumber))
                    .build());
        } else if (booking.getPaymentMethod() == PaymentMethod.TRANSFERENCIA) {
            if (proofFile == null || proofFile.isEmpty()) {
                throw new BusinessException("Adjunta una foto del comprobante de transferencia para liberar el pago");
            }
            String proofUrl = fileStorageService.store(proofFile, "payment-proofs");
            paymentRepository.save(paymentBuilder
                    .status(PaymentStatus.LIBERADO)
                    .transactionId(UUID.randomUUID().toString())
                    .proofUrl(proofUrl)
                    .build());
        } else {
            // EFECTIVO: el cobro ya ocurrio en persona, el cliente solo confirma y libera.
            paymentRepository.save(paymentBuilder
                    .status(PaymentStatus.LIBERADO)
                    .transactionId(UUID.randomUUID().toString())
                    .build());
        }

        BookingStatus previous = booking.getStatus();
        booking.setStatus(BookingStatus.APROBADO);
        booking.setUpdatedBy(currentUser());
        booking = bookingRepository.save(booking);
        recordHistory(booking, previous, BookingStatus.APROBADO, currentUser(), "Cliente valido el servicio y libero el pago");
        Booking savedBooking = booking;
        User providerUser = savedBooking.getProvider().getUser();
        String providerEmail = providerUser.getEmail();
        String folio = savedBooking.getFolio();
        notificationService.notify(providerUser, savedBooking, "BOOKING_APPROVED",
                "Pago liberado",
                "El cliente aprobo el servicio y se libero el pago del folio " + folio,
                "/prestador/contrataciones/" + savedBooking.getId());
        AfterCommitRunner.run(() -> emailService.sendBookingStatusNotification(providerEmail, folio, "APROBADO"));

        return buildDetail(booking);
    }

    @Override
    @Transactional
    public BookingDetailResponse openDispute(Long id, String reason, MultipartFile evidenceFile) {
        Booking booking = findOwnedByClient(id);
        if (booking.getStatus() != BookingStatus.CONCLUIDO) {
            throw new BusinessException("Solo puedes abrir una disputa en custodia cuando el prestador marco el servicio como concluido y antes de aprobar el pago");
        }
        if (reason == null || reason.isBlank()) {
            throw new BusinessException("Debes describir el motivo del reclamo para abrir la disputa");
        }

        String trimmedReason = reason.trim();
        String evidenceUrl = null;
        if (evidenceFile != null && !evidenceFile.isEmpty()) {
            evidenceUrl = fileStorageService.store(evidenceFile, "disputes");
        }

        User client = currentUser();
        BookingStatus previous = booking.getStatus();
        booking.setStatus(BookingStatus.EN_DISPUTA);
        booking.setDisputeReason(trimmedReason);
        booking.setDisputeEvidenceUrl(evidenceUrl);
        booking.setDisputedAt(LocalDateTime.now());
        booking.setUpdatedBy(client);
        booking = bookingRepository.save(booking);

        recordHistory(booking, previous, BookingStatus.EN_DISPUTA, client,
                "Cliente abrio disputa en custodia (pago retenido): " + trimmedReason);

        supportTicketRepository.save(SupportTicket.builder()
                .user(client)
                .booking(booking)
                .contactEmail(client.getEmail())
                .subject("Disputa en custodia — Folio " + booking.getFolio() + " (" + booking.getService().getTitle() + ")")
                .category(TicketCategory.DISPUTA_CONTRATACION)
                .message(trimmedReason + (evidenceUrl != null ? "\nEvidencia adjunta: " + evidenceUrl : ""))
                .status(TicketStatus.ABIERTO)
                .build());

        Booking savedBooking = booking;
        User providerUser = savedBooking.getProvider().getUser();
        String providerEmail = providerUser.getEmail();
        String folio = savedBooking.getFolio();
        notificationService.notify(providerUser, savedBooking, "BOOKING_DISPUTED",
                "Disputa abierta en tu servicio",
                "El cliente reporto una inconformidad en el folio " + folio
                        + ". El pago quedo retenido en custodia mientras Soporte NexJob media el caso.",
                "/prestador/contrataciones/" + savedBooking.getId());
        AfterCommitRunner.run(() -> emailService.sendBookingStatusNotification(providerEmail, folio, "EN_DISPUTA"));

        return buildDetail(booking);
    }

    @Override
    @Transactional
    public ReviewResponse addReview(Long id, Integer rating, String comment) {
        Booking booking = findOwnedByClient(id);
        if (booking.getStatus() != BookingStatus.APROBADO) {
            throw new BusinessException("Solo puedes calificar una contratacion ya aprobada y pagada");
        }
        if (reviewRepository.existsByBooking_Id(id)) {
            throw new BusinessException("Esta contratacion ya tiene una resena");
        }

        Review review = reviewRepository.save(Review.builder()
                .booking(booking)
                .client(booking.getClient())
                .provider(booking.getProvider())
                .rating(rating)
                .comment(comment)
                .build());

        ReviewResponse response = reviewMapper.toResponse(review);

        ProviderProfile provider = booking.getProvider();
        notificationService.notify(
                provider.getUser(), booking, "BOOKING_REVIEWED",
                "Nueva resena recibida",
                booking.getClient().getFirstName() + " te dejo una resena de " + rating + " estrellas",
                "/prestador/contrataciones/" + booking.getId());

        providerProfileRepository.refreshRatingStats(provider.getId());

        return response;
    }

    // ── Chat / Mensajeria interna por contratacion ───────────────

    @Override
    @Transactional(readOnly = true)
    public List<BookingMessageResponse> listMessages(Long bookingId) {
        Booking booking = findAccessibleForChat(bookingId);
        return messageRepository.findByBooking_IdOrderByCreatedAtAsc(booking.getId()).stream()
                .map(bookingMapper::toMessageResponse)
                .toList();
    }

    @Override
    @Transactional
    public BookingMessageResponse sendMessage(Long bookingId, BookingMessageRequest request) {
        User sender = currentUser();
        Booking booking = findAccessibleForChat(bookingId);

        if (CHAT_CLOSED_STATUSES.contains(booking.getStatus())) {
            throw new BusinessException("El chat de esta contratacion ya esta cerrado porque el servicio finalizo o fue cancelado");
        }

        String rawContent = request.content().trim();
        boolean shouldFilter = PRE_CONFIRMATION_STATUSES.contains(booking.getStatus());
        ContactLeakSanitizer.SanitizedResult sanitized = shouldFilter
                ? ContactLeakSanitizer.sanitize(rawContent)
                : new ContactLeakSanitizer.SanitizedResult(rawContent, false);

        String senderRole = sender.getRole() != null ? sender.getRole().getName().name() : "CLIENT";

        BookingMessage saved = messageRepository.save(BookingMessage.builder()
                .booking(booking)
                .sender(sender)
                .senderRole(senderRole)
                .content(sanitized.content())
                .wasFiltered(sanitized.wasFiltered())
                .build());

        BookingMessageResponse responseDto = bookingMapper.toMessageResponse(saved);
        notifyChatCounterpart(booking, sender, sanitized.content());

        Long clientId = booking.getClient() != null ? booking.getClient().getId() : null;
        Long providerUserId = (booking.getProvider() != null && booking.getProvider().getUser() != null)
                ? booking.getProvider().getUser().getId()
                : null;
        Long senderId = sender.getId();
        AfterCommitRunner.run(() -> pushChatMessageRealtime(clientId, providerUserId, senderId, responseDto));

        return responseDto;
    }

    @Override
    @Transactional
    public BookingMessageResponse sendMessageWithImage(Long bookingId, MultipartFile file, String caption) {
        User sender = currentUser();
        Booking booking = findAccessibleForChat(bookingId);

        if (CHAT_CLOSED_STATUSES.contains(booking.getStatus())) {
            throw new BusinessException("El chat de esta contratacion ya esta cerrado porque el servicio finalizo o fue cancelado");
        }

        String attachmentUrl = fileStorageService.store(file, "chat");
        String rawText = (caption != null && !caption.isBlank()) ? caption.trim() : "📷 Imagen adjunta";
        boolean shouldFilter = PRE_CONFIRMATION_STATUSES.contains(booking.getStatus());
        ContactLeakSanitizer.SanitizedResult sanitized = shouldFilter
                ? ContactLeakSanitizer.sanitize(rawText)
                : new ContactLeakSanitizer.SanitizedResult(rawText, false);

        String senderRole = sender.getRole() != null ? sender.getRole().getName().name() : "CLIENT";

        BookingMessage saved = messageRepository.save(BookingMessage.builder()
                .booking(booking)
                .sender(sender)
                .senderRole(senderRole)
                .content(sanitized.content())
                .attachmentUrl(attachmentUrl)
                .wasFiltered(sanitized.wasFiltered())
                .build());

        BookingMessageResponse responseDto = bookingMapper.toMessageResponse(saved);
        notifyChatCounterpart(booking, sender, "📷 " + sanitized.content());

        Long clientId = booking.getClient() != null ? booking.getClient().getId() : null;
        Long providerUserId = (booking.getProvider() != null && booking.getProvider().getUser() != null)
                ? booking.getProvider().getUser().getId()
                : null;
        Long senderId = sender.getId();
        AfterCommitRunner.run(() -> pushChatMessageRealtime(clientId, providerUserId, senderId, responseDto));

        return responseDto;
    }

    private void pushChatMessageRealtime(Long clientId, Long providerUserId, Long senderId, BookingMessageResponse messageDto) {
        if (clientId != null && !clientId.equals(senderId)) {
            notificationService.pushRealtimeEvent(clientId, "chat-message", messageDto);
        }
        if (providerUserId != null && !providerUserId.equals(senderId)) {
            notificationService.pushRealtimeEvent(providerUserId, "chat-message", messageDto);
        }
    }

    private void notifyChatCounterpart(Booking booking, User sender, String previewText) {
        String snippet = previewText.length() > 80 ? previewText.substring(0, 80) + "..." : previewText;
        boolean senderIsAdmin = sender.getRole() != null && sender.getRole().getName() == RoleName.ADMIN;
        boolean senderIsClient = booking.getClient().getId().equals(sender.getId());

        if (senderIsAdmin) {
            notificationService.notify(
                    booking.getClient(),
                    booking,
                    "BOOKING_MEDIATION_MESSAGE",
                    "Mensaje de Mediacion NexJob (" + booking.getFolio() + ")",
                    snippet,
                    "/mis-contrataciones/" + booking.getId()
            );
            User providerUser = booking.getProvider().getUser();
            if (providerUser != null) {
                notificationService.notify(
                        providerUser,
                        booking,
                        "BOOKING_MEDIATION_MESSAGE",
                        "Mensaje de Mediacion NexJob (" + booking.getFolio() + ")",
                        snippet,
                        "/prestador/contrataciones/" + booking.getId()
                );
            }
        } else if (senderIsClient) {
            User providerUser = booking.getProvider().getUser();
            if (providerUser != null) {
                notificationService.notify(
                        providerUser,
                        booking,
                        "BOOKING_MESSAGE",
                        "Nuevo mensaje del cliente (" + booking.getFolio() + ")",
                        sender.getFirstName() + ": " + snippet,
                        "/prestador/contrataciones/" + booking.getId()
                );
            }
        } else {
            notificationService.notify(
                    booking.getClient(),
                    booking,
                    "BOOKING_MESSAGE",
                    "Nuevo mensaje de " + booking.getProvider().getBusinessName(),
                    snippet,
                    "/mis-contrataciones/" + booking.getId()
            );
        }
    }

    private Booking findAccessibleForChat(Long bookingId) {
        User user = currentUser();
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Contratacion no encontrada: " + bookingId));

        boolean isAdmin = user.getRole() != null && user.getRole().getName() == RoleName.ADMIN;
        boolean isClientOwner = booking.getClient() != null && booking.getClient().getId().equals(user.getId());
        boolean isProviderOwner = booking.getProvider() != null
                && booking.getProvider().getUser() != null
                && booking.getProvider().getUser().getId().equals(user.getId());

        if (!isAdmin && !isClientOwner && !isProviderOwner) {
            throw new AccessDeniedException("No tienes permiso para ver o enviar mensajes en esta contratacion");
        }
        return booking;
    }

    // ── Prestador ────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public List<BookingSummaryResponse> getProviderBoard() {
        return bookingRepository.findByProvider_IdOrderByScheduledAtAsc(myProvider().getId()).stream()
                .map(bookingMapper::toSummary)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookingSummaryResponse> getProviderCalendar(LocalDateTime from, LocalDateTime to) {
        return bookingRepository.findByProvider_IdAndScheduledAtBetweenAndStatusNotInOrderByScheduledAtAsc(
                        myProvider().getId(), from, to, BookingStatus.SLOT_RELEASED)
                .stream()
                .map(bookingMapper::toSummary)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProviderTimeOffResponse> getProviderTimeOff(LocalDateTime from, LocalDateTime to) {
        Long providerId = myProvider().getId();
        List<ProviderTimeOff> list = (from != null && to != null)
                ? providerTimeOffRepository.findByProvider_IdAndEndAtGreaterThanEqualAndStartAtLessThanEqualOrderByStartAtAsc(providerId, from, to)
                : providerTimeOffRepository.findByProvider_IdOrderByStartAtAsc(providerId);
        return list.stream()
                .map(t -> ProviderTimeOffResponse.builder()
                        .id(t.getId())
                        .startAt(t.getStartAt())
                        .endAt(t.getEndAt())
                        .reason(t.getReason())
                        .createdAt(t.getCreatedAt())
                        .build())
                .toList();
    }

    @Override
    @Transactional
    public ProviderTimeOffResponse createProviderTimeOff(ProviderTimeOffRequest request) {
        ProviderProfile provider = myProvider();
        LocalDateTime start = request.startAt();
        LocalDateTime end = request.endAt();
        if (!end.isAfter(start)) {
            throw new BusinessException("La fecha/hora de fin del bloqueo debe ser posterior a la de inicio");
        }

        // Verificar que no tenga visitas ya aceptadas o en proceso en ese rango
        List<Booking> activeInRange = bookingRepository.findByProvider_IdAndScheduledAtBetweenAndStatusNotInOrderByScheduledAtAsc(
                provider.getId(),
                start.minusDays(1),
                end.plusDays(1),
                BookingStatus.SLOT_RELEASED
        );
        if (activeInRange != null) {
            for (Booking b : activeInRange) {
                if (b.getScheduledAt() == null) continue;
                if (b.getStatus() != BookingStatus.ACEPTADO && b.getStatus() != BookingStatus.EN_PROCESO) continue;
                LocalDateTime bStart = b.getScheduledAt();
                LocalDateTime bEnd = b.getScheduledEndAt() != null ? b.getScheduledEndAt() : bStart.plusMinutes(120);
                if (bStart.isBefore(end) && bEnd.isAfter(start)) {
                    throw new BusinessException("No puedes bloquear este horario porque ya tienes una visita confirmada (folio "
                            + b.getFolio() + " a las " + bStart.toLocalTime() + ")");
                }
            }
        }

        ProviderTimeOff saved = providerTimeOffRepository.save(ProviderTimeOff.builder()
                .provider(provider)
                .startAt(start)
                .endAt(end)
                .reason(request.reason() != null && !request.reason().isBlank() ? request.reason().trim() : "Dia libre / Horario bloqueado")
                .build());

        return ProviderTimeOffResponse.builder()
                .id(saved.getId())
                .startAt(saved.getStartAt())
                .endAt(saved.getEndAt())
                .reason(saved.getReason())
                .createdAt(saved.getCreatedAt())
                .build();
    }

    @Override
    @Transactional
    public void deleteProviderTimeOff(Long timeOffId) {
        ProviderProfile provider = myProvider();
        ProviderTimeOff item = providerTimeOffRepository.findByIdAndProvider_Id(timeOffId, provider.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Bloqueo de agenda no encontrado: " + timeOffId));
        providerTimeOffRepository.delete(item);
    }

    @Override
    @Transactional(readOnly = true)
    public BookingDetailResponse getProviderDetail(Long id) {
        return buildDetail(findOwnedByProvider(id));
    }

    @Override
    @Transactional
    public BookingDetailResponse updateStatus(Long id, BookingStatus newStatus, String note) {
        Booking booking = findOwnedByProvider(id);
        BookingStatus previous = booking.getStatus();

        if (!PROVIDER_TRANSITIONS.getOrDefault(previous, Set.of()).contains(newStatus)) {
            throw new BusinessException("No se puede mover la contratacion de " + previous + " a " + newStatus);
        }
        if (previous == BookingStatus.SOLICITADO && newStatus == BookingStatus.ACEPTADO
                && booking.getService().getPriceType() == PriceType.COTIZACION
                && booking.getQuoteTotal() == null) {
            throw new BusinessException("Este servicio es \"a cotizar\": envia tu cotizacion en vez de aceptar directamente");
        }
        if (newStatus == BookingStatus.EN_PROCESO) {
            if (booking.getRescheduleStatus() == RescheduleStatus.PENDIENTE) {
                throw new BusinessException("Hay un cambio de fecha/horario pendiente de respuesta del cliente. Espera a que lo apruebe o rechace antes de iniciar el servicio");
            }
            if (booking.getScheduledAt() == null) {
                throw new BusinessException("Esta contratacion no tiene una fecha y hora programada para poder iniciarse");
            }
            LocalDateTime earliestAllowedStart = booking.getScheduledAt().minusMinutes(EARLY_START_TOLERANCE_MINUTES);
            if (LocalDateTime.now().isBefore(earliestAllowedStart)) {
                throw new BusinessException("No puedes iniciar el servicio antes de la fecha y hora programada ("
                        + booking.getScheduledAt().format(SCHEDULE_FORMATTER)
                        + "). Si te desocupaste antes o necesitas adelantar la cita, solicita un cambio de fecha/horario para que el cliente lo apruebe.");
            }
        }
        if (newStatus == BookingStatus.CONCLUIDO) {
            if (booking.getExtraChargeStatus() == ExtraChargeStatus.PENDIENTE) {
                throw new BusinessException("Hay un cargo adicional pendiente de respuesta del cliente. Espera a que lo autorice o rechace antes de concluir el servicio");
            }
            if (booking.getRescheduleStatus() == RescheduleStatus.PENDIENTE) {
                throw new BusinessException("Hay un cambio de fecha/horario pendiente de respuesta del cliente.");
            }
            if (evidenceRepository.findByBooking_IdOrderByCreatedAtAsc(id).isEmpty()) {
                throw new BusinessException("Sube al menos una evidencia antes de marcar el servicio como concluido");
            }
        }

        booking.setStatus(newStatus);
        booking.setUpdatedBy(currentUser());
        booking = bookingRepository.save(booking);
        recordHistory(booking, previous, newStatus, currentUser(), note);
        Booking savedBooking = booking;
        String clientEmail = savedBooking.getClient().getEmail();
        String folio = savedBooking.getFolio();
        String statusTitle = (previous == BookingStatus.COTIZACION_ACEPTADA && newStatus == BookingStatus.ACEPTADO)
                ? "¡Visita confirmada por el prestador!"
                : titleForStatus(newStatus);
        String statusBody = (previous == BookingStatus.COTIZACION_ACEPTADA && newStatus == BookingStatus.ACEPTADO)
                ? savedBooking.getProvider().getBusinessName() + " confirmo la visita de tu cotizacion aceptada (folio " + folio + ")"
                : bodyForStatus(newStatus, savedBooking);
        notificationService.notify(savedBooking.getClient(), savedBooking, "BOOKING_" + newStatus.name(),
                statusTitle, statusBody, "/mis-contrataciones/" + savedBooking.getId());
        AfterCommitRunner.run(() -> emailService.sendBookingStatusNotification(clientEmail, folio, newStatus.name()));

        return buildDetail(booking);
    }

    @Override
    @Transactional
    public BookingDetailResponse requestExtraCharge(Long id, ExtraChargeRequest request) {
        Booking booking = findOwnedByProvider(id);
        if (!EXTRA_CHARGE_ALLOWED_STATUSES.contains(booking.getStatus())) {
            throw new BusinessException("Solo puedes solicitar un cargo adicional cuando el servicio esta aceptado o en proceso");
        }
        if (booking.getExtraChargeStatus() == ExtraChargeStatus.PENDIENTE) {
            throw new BusinessException("Ya existe un cargo adicional pendiente de autorizacion por el cliente");
        }

        BigDecimal amount = request.getAmount();
        String reason = request.getReason().trim();

        booking.setExtraChargeAmount(amount);
        booking.setExtraChargeReason(reason);
        booking.setExtraChargeStatus(ExtraChargeStatus.PENDIENTE);
        booking.setUpdatedBy(currentUser());
        booking = bookingRepository.save(booking);

        recordHistory(booking, booking.getStatus(), booking.getStatus(), currentUser(),
                "Prestador solicito cargo adicional por $" + amount + " MXN: " + reason);

        Booking savedBooking = booking;
        notificationService.notify(
                savedBooking.getClient(), savedBooking, "BOOKING_EXTRA_CHARGE_REQUESTED",
                "Solicitud de cargo adicional en sitio",
                savedBooking.getProvider().getBusinessName() + " solicito un ajuste de $" + amount
                        + " MXN en tu servicio (folio " + savedBooking.getFolio() + "). Revisa y autoriza o rechaza.",
                "/mis-contrataciones/" + savedBooking.getId());

        return buildDetail(booking);
    }

    @Override
    @Transactional
    public BookingDetailResponse respondExtraCharge(Long id, ExtraChargeDecisionRequest request) {
        Booking booking = findOwnedByClient(id);
        if (booking.getExtraChargeStatus() != ExtraChargeStatus.PENDIENTE || booking.getExtraChargeAmount() == null) {
            throw new BusinessException("No hay ningun cargo adicional pendiente de respuesta en esta contratacion");
        }

        boolean approved = Boolean.TRUE.equals(request.getApproved());
        BigDecimal extraAmount = booking.getExtraChargeAmount();
        String noteSuffix = (request.getNote() != null && !request.getNote().isBlank())
                ? " (" + request.getNote().trim() + ")"
                : "";

        if (approved) {
            BigDecimal currentPrice = booking.getAgreedPrice() != null ? booking.getAgreedPrice() : BigDecimal.ZERO;
            booking.setAgreedPrice(currentPrice.add(extraAmount));
            booking.setExtraChargeStatus(ExtraChargeStatus.APROBADO);
            recordHistory(booking, booking.getStatus(), booking.getStatus(), currentUser(),
                    "Cliente aprobo el cargo adicional por $" + extraAmount + " MXN. Nuevo total acordado: $" + booking.getAgreedPrice() + " MXN" + noteSuffix);
        } else {
            booking.setExtraChargeStatus(ExtraChargeStatus.RECHAZADO);
            recordHistory(booking, booking.getStatus(), booking.getStatus(), currentUser(),
                    "Cliente rechazo el cargo adicional por $" + extraAmount + " MXN" + noteSuffix);
        }

        booking.setUpdatedBy(currentUser());
        booking = bookingRepository.save(booking);

        Booking savedBooking = booking;
        notificationService.notify(
                savedBooking.getProvider().getUser(), savedBooking,
                approved ? "BOOKING_EXTRA_CHARGE_APPROVED" : "BOOKING_EXTRA_CHARGE_REJECTED",
                approved ? "Cargo adicional autorizado" : "Cargo adicional rechazado",
                savedBooking.getClient().getFirstName() + " " + (approved ? "autorizo" : "rechazo")
                        + " el cargo adicional de $" + extraAmount + " MXN (folio " + savedBooking.getFolio() + ")",
                "/prestador/contrataciones/" + savedBooking.getId());

        return buildDetail(booking);
    }

    @Override
    @Transactional
    public BookingDetailResponse requestReschedule(Long id, BookingRescheduleRequest request) {
        Booking booking = findOwnedByProvider(id);
        boolean allowedOnsiteVisit = booking.getStatus() == BookingStatus.SOLICITADO
                && Boolean.TRUE.equals(booking.getRequiresOnsiteVisit());
        if (!RESCHEDULE_ALLOWED_STATUSES.contains(booking.getStatus()) && !allowedOnsiteVisit) {
            throw new BusinessException("Solo puedes solicitar un cambio de fecha/horario cuando el servicio esta aceptado o con visita programada");
        }
        if (booking.getRescheduleStatus() == RescheduleStatus.PENDIENTE) {
            throw new BusinessException("Ya existe una solicitud de cambio de fecha/horario pendiente de aprobacion por el cliente");
        }

        LocalDateTime proposedStart = request.proposedScheduledAt();
        if (proposedStart == null || proposedStart.isBefore(LocalDateTime.now().minusMinutes(5))) {
            throw new BusinessException("La nueva fecha y hora propuesta debe ser actual o posterior a la hora actual");
        }
        if (booking.getScheduledAt() != null && booking.getScheduledAt().equals(proposedStart)) {
            throw new BusinessException("La nueva fecha y hora propuesta debe ser diferente a la fecha programada actual");
        }

        boolean onsiteOnly = allowedOnsiteVisit;
        LocalDateTime proposedEnd = computeScheduledEndAt(booking.getService(), proposedStart, onsiteOnly);
        validateProviderSlotAvailable(booking.getProvider().getId(), proposedStart, proposedEnd, booking.getId());

        String trimmedReason = request.reason().trim();
        booking.setProposedScheduledAt(proposedStart);
        booking.setProposedScheduledEndAt(proposedEnd);
        booking.setRescheduleReason(trimmedReason);
        booking.setRescheduleStatus(RescheduleStatus.PENDIENTE);
        booking.setRescheduleRequestedAt(LocalDateTime.now());
        booking.setRescheduleResponseNote(null);
        booking.setUpdatedBy(currentUser());
        booking = bookingRepository.save(booking);

        recordHistory(booking, booking.getStatus(), booking.getStatus(), currentUser(),
                "Prestador solicito cambio de fecha/horario para el " + proposedStart.format(SCHEDULE_FORMATTER) + ": " + trimmedReason);

        Booking savedBooking = booking;
        notificationService.notify(
                savedBooking.getClient(), savedBooking, "BOOKING_RESCHEDULE_REQUESTED",
                "Solicitud de cambio de fecha/horario",
                savedBooking.getProvider().getBusinessName() + " propuso cambiar la fecha/horario de tu servicio al "
                        + proposedStart.format(SCHEDULE_FORMATTER) + " (folio " + savedBooking.getFolio() + "). Revisa y aprueba o rechaza.",
                "/mis-contrataciones/" + savedBooking.getId());

        return buildDetail(booking);
    }

    @Override
    @Transactional
    public BookingDetailResponse respondReschedule(Long id, RescheduleDecisionRequest request) {
        Booking booking = findOwnedByClient(id);
        if (booking.getRescheduleStatus() != RescheduleStatus.PENDIENTE || booking.getProposedScheduledAt() == null) {
            throw new BusinessException("No hay ninguna solicitud de cambio de fecha/horario pendiente de respuesta en esta contratacion");
        }

        boolean approved = Boolean.TRUE.equals(request.approved());
        LocalDateTime proposedStart = booking.getProposedScheduledAt();
        boolean onsiteOnly = booking.getStatus() == BookingStatus.SOLICITADO && Boolean.TRUE.equals(booking.getRequiresOnsiteVisit());
        LocalDateTime proposedEnd = booking.getProposedScheduledEndAt() != null
                ? booking.getProposedScheduledEndAt()
                : computeScheduledEndAt(booking.getService(), proposedStart, onsiteOnly);
        String cleanNote = (request.note() != null && !request.note().isBlank()) ? request.note().trim() : null;
        String noteSuffix = cleanNote != null ? " (" + cleanNote + ")" : "";

        if (approved) {
            validateProviderSlotAvailable(booking.getProvider().getId(), proposedStart, proposedEnd, booking.getId());
            LocalDateTime previousScheduled = booking.getScheduledAt();
            booking.setScheduledAt(proposedStart);
            booking.setScheduledEndAt(proposedEnd);
            if (booking.getEstimatedDeliveryDate() != null) {
                booking.setEstimatedDeliveryDate(proposedStart.toLocalDate());
            }
            booking.setRescheduleStatus(RescheduleStatus.APROBADO);
            booking.setRescheduleResponseNote(cleanNote);
            recordHistory(booking, booking.getStatus(), booking.getStatus(), currentUser(),
                    "Cliente aprobo el cambio de fecha/horario. Nueva cita: " + proposedStart.format(SCHEDULE_FORMATTER)
                            + (previousScheduled != null ? " (anterior: " + previousScheduled.format(SCHEDULE_FORMATTER) + ")" : "")
                            + noteSuffix);
        } else {
            booking.setRescheduleStatus(RescheduleStatus.RECHAZADO);
            booking.setRescheduleResponseNote(cleanNote);
            recordHistory(booking, booking.getStatus(), booking.getStatus(), currentUser(),
                    "Cliente rechazo el cambio de fecha/horario propuesto (" + proposedStart.format(SCHEDULE_FORMATTER)
                            + "). Se mantiene el horario original" + noteSuffix);
        }

        booking.setUpdatedBy(currentUser());
        booking = bookingRepository.save(booking);

        Booking savedBooking = booking;
        notificationService.notify(
                savedBooking.getProvider().getUser(), savedBooking,
                approved ? "BOOKING_RESCHEDULE_APPROVED" : "BOOKING_RESCHEDULE_REJECTED",
                approved ? "Cambio de horario aprobado" : "Cambio de horario rechazado",
                savedBooking.getClient().getFirstName() + " " + (approved ? "aprobo" : "rechazo")
                        + " el cambio de fecha/horario para el " + proposedStart.format(SCHEDULE_FORMATTER)
                        + " (folio " + savedBooking.getFolio() + ")",
                "/prestador/contrataciones/" + savedBooking.getId());

        return buildDetail(booking);
    }

    private void validateProviderSlotAvailable(Long providerId, LocalDateTime proposedStart, LocalDateTime proposedEnd, Long excludeBookingId) {
        List<Booking> nearbyBookings = bookingRepository.findByProvider_IdAndScheduledAtBetweenAndStatusNotInOrderByScheduledAtAsc(
                providerId,
                proposedStart.minusDays(1),
                proposedEnd.plusDays(1),
                BookingStatus.SLOT_RELEASED
        );
        if (nearbyBookings != null) {
            for (Booking existing : nearbyBookings) {
                if (excludeBookingId != null && existing.getId() != null && existing.getId().equals(excludeBookingId)) {
                    continue;
                }
                if (existing.getScheduledAt() == null) continue;
                LocalDateTime existingStart = existing.getScheduledAt();
                LocalDateTime existingEnd = existing.getScheduledEndAt() != null
                        ? existing.getScheduledEndAt()
                        : existingStart.plusMinutes(120);
                if (existingStart.isBefore(proposedEnd) && existingEnd.isAfter(proposedStart)) {
                    throw new BusinessException("El horario propuesto se traslapa con otro servicio de la agenda del prestador ("
                            + existingStart.toLocalTime() + " a " + existingEnd.toLocalTime() + "). Elige otro horario.");
                }
            }
        }

        if (providerTimeOffRepository != null
                && providerTimeOffRepository.existsByProvider_IdAndStartAtLessThanAndEndAtGreaterThan(
                        providerId, proposedEnd, proposedStart)) {
            throw new BusinessException("El prestador tiene bloqueado ese horario en su agenda. Elige otra fecha u horario.");
        }
    }

    @Override
    @Transactional
    public BookingDetailResponse submitQuote(Long id, BookingQuoteRequest request) {
        Booking booking = findOwnedByProvider(id);
        if (booking.getStatus() != BookingStatus.SOLICITADO && booking.getStatus() != BookingStatus.COTIZADO) {
            throw new BusinessException("Solo puedes cotizar una solicitud que aun esta pendiente o en revision");
        }
        if (booking.getService().getPriceType() != PriceType.COTIZACION) {
            throw new BusinessException("Este servicio no es \"a cotizar\": usa Aceptar/Rechazar directamente");
        }
        if (request.getEstimatedDeliveryDate() != null && !request.getEstimatedDeliveryDate().isAfter(LocalDate.now())) {
            throw new BusinessException("La fecha estimada de entrega debe ser posterior a hoy");
        }
        if (request.getProposedScheduledAt() != null) {
            if (!request.getProposedScheduledAt().isAfter(LocalDateTime.now())) {
                throw new BusinessException("La fecha y hora propuesta para realizar el servicio debe ser posterior a la actual");
            }
            LocalDateTime proposedEnd = computeScheduledEndAt(booking.getService(), request.getProposedScheduledAt(), false);
            validateProviderSlotAvailable(booking.getProvider().getId(), request.getProposedScheduledAt(), proposedEnd, booking.getId());
            booking.setScheduledAt(request.getProposedScheduledAt());
            booking.setScheduledEndAt(proposedEnd);
            if (request.getEstimatedDeliveryDate() == null) {
                booking.setEstimatedDeliveryDate(request.getProposedScheduledAt().toLocalDate());
            } else {
                booking.setEstimatedDeliveryDate(request.getEstimatedDeliveryDate());
            }
        } else {
            booking.setEstimatedDeliveryDate(request.getEstimatedDeliveryDate());
        }

        if (request.getItems() == null || request.getItems().isEmpty()) {
            throw new BusinessException("Agrega al menos un concepto a la cotizacion");
        }

        List<BookingQuoteItem> items = request.getItems().stream().map(i -> {
            String concept = i.getConcept() != null ? i.getConcept().trim() : "";
            if (concept.isEmpty()) {
                throw new BusinessException("El concepto de cada partida es obligatorio");
            }
            String unit = i.getUnit() != null ? i.getUnit().trim() : "";
            if (unit.isEmpty()) {
                throw new BusinessException("La unidad es obligatoria para \"" + concept + "\"");
            }
            BigDecimal quantity = i.getQuantity();
            if (quantity == null) {
                throw new BusinessException("La cantidad es obligatoria para \"" + concept + "\"");
            }
            if (quantity.compareTo(BigDecimal.ZERO) < 0) {
                throw new BusinessException("La cantidad en \"" + concept + "\" no puede ser negativa");
            }
            if (quantity.compareTo(MIN_QUOTE_QUANTITY) < 0) {
                throw new BusinessException("La cantidad minima para \"" + concept + "\" es 1");
            }
            if (quantity.compareTo(MAX_QUOTE_QUANTITY) > 0) {
                throw new BusinessException("La cantidad en \"" + concept + "\" excede el maximo permitido (99,999.99)");
            }
            if (quantity.stripTrailingZeros().scale() > 2) {
                throw new BusinessException("La cantidad en \"" + concept + "\" solo permite hasta 2 decimales");
            }

            QuoteItemType resolvedType = i.getItemType() != null
                    ? i.getItemType()
                    : ("servicio".equalsIgnoreCase(unit) ? QuoteItemType.MANO_DE_OBRA : QuoteItemType.MATERIAL);

            BigDecimal rawUnitCost = i.getUnitCost();
            BigDecimal unitCost;
            if (resolvedType == QuoteItemType.MATERIAL_CLIENTE_APORTA) {
                unitCost = rawUnitCost != null ? rawUnitCost : BigDecimal.ZERO;
                if (unitCost.compareTo(BigDecimal.ZERO) < 0) {
                    throw new BusinessException("El costo unitario no puede ser negativo");
                }
            } else {
                if (rawUnitCost == null) {
                    throw new BusinessException("El costo unitario es obligatorio para \"" + concept + "\"");
                }
                if (rawUnitCost.compareTo(BigDecimal.ZERO) < 0) {
                    throw new BusinessException("El costo unitario no puede ser negativo");
                }
                if (rawUnitCost.compareTo(MIN_BILLABLE_UNIT_COST) < 0) {
                    throw new BusinessException("El costo unitario en \"" + concept + "\" debe ser mayor a $0.00 MXN");
                }
                unitCost = rawUnitCost;
            }
            if (unitCost.compareTo(MAX_QUOTE_PRICE) > 0) {
                throw new BusinessException("El costo unitario en \"" + concept + "\" excede el limite permitido ($9,999,999.99 MXN)");
            }
            if (unitCost.stripTrailingZeros().scale() > 2) {
                throw new BusinessException("El costo unitario en \"" + concept + "\" solo permite hasta 2 decimales");
            }

            BookingQuoteItem item = new BookingQuoteItem();
            item.setConcept(concept);
            item.setQuantity(quantity.stripTrailingZeros().scale() < 0 ? quantity.setScale(0, RoundingMode.HALF_UP) : quantity);
            item.setUnit(unit);
            item.setUnitCost(unitCost.setScale(2, RoundingMode.HALF_UP));
            item.setItemType(resolvedType);
            return item;
        }).toList();
        BigDecimal total = items.stream()
                .filter(i -> i.getItemType() == null || i.getItemType().isIncludedInTotal())
                .map(i -> i.getQuantity().multiply(i.getUnitCost()).setScale(2, RoundingMode.HALF_UP))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        if (total.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("El monto total de la cotizacion debe ser mayor a $0.00 MXN");
        }
        if (total.compareTo(MAX_QUOTE_TOTAL) > 0) {
            throw new BusinessException("El monto total de la cotizacion excede el limite permitido");
        }

        if (Boolean.TRUE.equals(request.getApplyDiagnosticFeeDiscount())
                && booking.getDiagnosticVisitFee() != null
                && booking.getDiagnosticVisitFee().compareTo(BigDecimal.ZERO) > 0
                && !Boolean.FALSE.equals(booking.getDiagnosticFeeDeductible())) {
            total = total.subtract(booking.getDiagnosticVisitFee()).max(BigDecimal.ZERO);
        }

        boolean isRevision = booking.getQuoteSentAt() != null || booking.getQuoteRevisionNote() != null;
        int nextVersion = isRevision
                ? (booking.getQuoteVersion() != null ? booking.getQuoteVersion() : 1) + 1
                : 1;

        BookingStatus previous = booking.getStatus();
        booking.setQuoteItems(items);
        booking.setQuoteNote(request.getNote());
        booking.setQuoteTotal(total);
        booking.setQuoteSentAt(LocalDateTime.now());
        booking.setQuoteVersion(nextVersion);
        booking.setQuoteRevisionNote(null);
        booking.setStatus(BookingStatus.COTIZADO);
        booking.setUpdatedBy(currentUser());
        booking = bookingRepository.save(booking);
        String historyLabel = nextVersion > 1
                ? "Cotizacion actualizada (v" + nextVersion + ") por " + total + " MXN"
                : "Cotizacion enviada por " + total + " MXN";
        recordHistory(booking, previous, BookingStatus.COTIZADO, currentUser(), historyLabel);

        Booking savedBooking = booking;
        String clientEmail = savedBooking.getClient().getEmail();
        String folio = savedBooking.getFolio();
        String notifTitle = nextVersion > 1
                ? "Cotizacion actualizada (v" + nextVersion + ")"
                : titleForStatus(BookingStatus.COTIZADO);
        notificationService.notify(savedBooking.getClient(), savedBooking, "BOOKING_COTIZADO",
                notifTitle, bodyForStatus(BookingStatus.COTIZADO, savedBooking),
                "/mis-contrataciones/" + savedBooking.getId());
        AfterCommitRunner.run(() -> emailService.sendBookingStatusNotification(clientEmail, folio, "COTIZADO"));

        return buildDetail(booking);
    }

    @Override
    @Transactional
    public BookingDetailResponse requestOnsiteVisit(Long id, OnsiteVisitProposalRequest request) {
        Booking booking = findOwnedByProvider(id);
        if (booking.getStatus() != BookingStatus.SOLICITADO) {
            throw new BusinessException("Solo puedes solicitar visita de levantamiento en solicitudes pendientes de cotizar");
        }
        if (booking.getService().getPriceType() != PriceType.COTIZACION) {
            throw new BusinessException("La propuesta de visita previa aplica unicamente a servicios 'a cotizar'");
        }
        if (request.getProposedScheduledAt() == null || !request.getProposedScheduledAt().isAfter(LocalDateTime.now())) {
            throw new BusinessException("La fecha propuesta para la visita de levantamiento debe ser posterior a la actual");
        }
        if (request.getDiagnosticVisitFee() != null) {
            if (request.getDiagnosticVisitFee().compareTo(BigDecimal.ZERO) < 0) {
                throw new BusinessException("El costo de la visita de evaluacion no puede ser negativo");
            }
            if (request.getDiagnosticVisitFee().compareTo(MAX_QUOTE_PRICE) > 0) {
                throw new BusinessException("El costo de la visita de evaluacion excede el limite permitido");
            }
            if (request.getDiagnosticVisitFee().stripTrailingZeros().scale() > 2) {
                throw new BusinessException("El costo de la visita de evaluacion solo permite hasta 2 decimales");
            }
        }
        if ((request.getEstimatedMinPrice() != null && request.getEstimatedMinPrice().compareTo(BigDecimal.ZERO) < 0)
                || (request.getEstimatedMaxPrice() != null && request.getEstimatedMaxPrice().compareTo(BigDecimal.ZERO) < 0)) {
            throw new BusinessException("El rango estimado no puede contener valores negativos");
        }
        if ((request.getEstimatedMinPrice() != null && request.getEstimatedMinPrice().compareTo(MAX_QUOTE_PRICE) > 0)
                || (request.getEstimatedMaxPrice() != null && request.getEstimatedMaxPrice().compareTo(MAX_QUOTE_PRICE) > 0)) {
            throw new BusinessException("El rango estimado excede el limite permitido");
        }
        if ((request.getEstimatedMinPrice() != null && request.getEstimatedMinPrice().stripTrailingZeros().scale() > 2)
                || (request.getEstimatedMaxPrice() != null && request.getEstimatedMaxPrice().stripTrailingZeros().scale() > 2)) {
            throw new BusinessException("El rango estimado solo permite hasta 2 decimales");
        }
        if (request.getEstimatedMinPrice() != null && request.getEstimatedMaxPrice() != null
                && request.getEstimatedMaxPrice().compareTo(request.getEstimatedMinPrice()) < 0) {
            throw new BusinessException("El rango maximo estimado no puede ser menor al rango minimo");
        }

        Long providerId = booking.getProvider().getId();
        LocalDateTime proposedStart = request.getProposedScheduledAt();
        LocalDateTime proposedEnd = computeScheduledEndAt(booking.getService(), proposedStart, true);

        List<Booking> nearbyBookings = bookingRepository.findByProvider_IdAndScheduledAtBetweenAndStatusNotInOrderByScheduledAtAsc(
                providerId,
                proposedStart.minusDays(1),
                proposedEnd.plusDays(1),
                BookingStatus.SLOT_RELEASED
        );
        if (nearbyBookings != null) {
            for (Booking existing : nearbyBookings) {
                if (existing.getId() != null && existing.getId().equals(booking.getId())) continue;
                if (existing.getScheduledAt() == null) continue;
                LocalDateTime existingStart = existing.getScheduledAt();
                LocalDateTime existingEnd = existing.getScheduledEndAt() != null
                        ? existing.getScheduledEndAt()
                        : existingStart.plusMinutes(120);
                if (existingStart.isBefore(proposedEnd) && existingEnd.isAfter(proposedStart)) {
                    throw new BusinessException("El horario propuesto se traslapa con otro servicio de tu agenda ("
                            + existingStart.toLocalTime() + " a " + existingEnd.toLocalTime() + "). Elige otro horario.");
                }
            }
        }

        if (providerTimeOffRepository != null
                && providerTimeOffRepository.existsByProvider_IdAndStartAtLessThanAndEndAtGreaterThan(
                        providerId, proposedEnd, proposedStart)) {
            throw new BusinessException("Tienes bloqueado ese horario en tu agenda. Elige otra fecha u horario para la visita.");
        }

        BigDecimal visitFee = request.getDiagnosticVisitFee() != null ? request.getDiagnosticVisitFee() : BigDecimal.ZERO;
        boolean deductible = request.getDiagnosticFeeDeductible() == null || request.getDiagnosticFeeDeductible();
        String trimmedNotes = (request.getNotes() != null && !request.getNotes().isBlank()) ? request.getNotes().trim() : null;

        booking.setRequiresOnsiteVisit(true);
        booking.setOnsiteVisitProposedBy("PROVIDER");
        booking.setOnsiteVisitStatus(OnsiteVisitStatus.PENDIENTE_CLIENTE);
        booking.setOnsiteVisitProposedAt(proposedStart);
        booking.setOnsiteVisitResponseNote(null);
        booking.setScheduledAt(proposedStart);
        booking.setScheduledEndAt(proposedEnd);
        booking.setDiagnosticVisitFee(visitFee);
        booking.setDiagnosticFeeDeductible(deductible);
        booking.setEstimatedMinPrice(request.getEstimatedMinPrice());
        booking.setEstimatedMaxPrice(request.getEstimatedMaxPrice());
        booking.setOnsiteVisitNotes(trimmedNotes);
        booking.setUpdatedBy(currentUser());
        booking = bookingRepository.save(booking);

        StringBuilder historyMsg = new StringBuilder("Prestador solicito visita previa de evaluacion en sitio");
        if (visitFee.compareTo(BigDecimal.ZERO) > 0) {
            historyMsg.append(" (costo visita: $").append(visitFee).append(" MXN")
                    .append(deductible ? ", 100% deducible al aceptar cotizacion)" : ")");
        } else {
            historyMsg.append(" (visita sin costo)");
        }
        if (request.getEstimatedMinPrice() != null && request.getEstimatedMaxPrice() != null) {
            historyMsg.append(". Rango estimado preliminar: $").append(request.getEstimatedMinPrice())
                    .append(" - $").append(request.getEstimatedMaxPrice()).append(" MXN");
        }
        recordHistory(booking, BookingStatus.SOLICITADO, BookingStatus.SOLICITADO, currentUser(), historyMsg.toString());

        StringBuilder chatSummary = new StringBuilder("📍 Propuse una visita previa de evaluacion para el ")
                .append(proposedStart.format(SCHEDULE_FORMATTER));
        if (visitFee.compareTo(BigDecimal.ZERO) > 0) {
            chatSummary.append(" (costo de visita: $").append(visitFee).append(" MXN")
                    .append(deductible ? ", 100% bonificable al aceptar la cotizacion)" : ")");
        } else {
            chatSummary.append(" (sin costo)");
        }
        if (trimmedNotes != null) {
            chatSummary.append(". A revisar: ").append(trimmedNotes);
        }
        chatSummary.append(". Si necesitas otro horario, acuerdalo conmigo por este chat.");
        postOnsiteVisitChatMessage(booking, currentUser(), chatSummary.toString());

        Booking savedBooking = booking;
        notificationService.notify(
                savedBooking.getClient(), savedBooking, "BOOKING_ONSITE_VISIT_PROPOSED",
                "El prestador requiere visita de evaluacion en sitio",
                savedBooking.getProvider().getBusinessName()
                        + " propuso acudir a revisar en sitio el " + proposedStart.format(SCHEDULE_FORMATTER)
                        + " antes de darte el precio definitivo (folio " + savedBooking.getFolio()
                        + "). Acepta o acuerda otro horario en el chat.",
                "/mis-contrataciones/" + savedBooking.getId());

        return buildDetail(booking);
    }

    @Override
    @Transactional
    public BookingDetailResponse respondOnsiteVisitByClient(Long id, OnsiteVisitDecisionRequest request) {
        Booking booking = findOwnedByClient(id);
        if (booking.getStatus() != BookingStatus.SOLICITADO || !Boolean.TRUE.equals(booking.getRequiresOnsiteVisit())) {
            throw new BusinessException("No hay una solicitud de visita previa activa en esta contratacion");
        }

        String decision = request.decision() != null ? request.decision().trim().toUpperCase() : "";
        String cleanNote = (request.note() != null && !request.note().isBlank()) ? request.note().trim() : null;
        OnsiteVisitStatus currentStatus = resolveEffectiveOnsiteVisitStatus(booking);
        User clientUser = currentUser();

        switch (decision) {
            case "ACCEPT" -> {
                if (currentStatus == OnsiteVisitStatus.CONFIRMADA) {
                    throw new BusinessException("La visita previa de evaluacion ya se encuentra confirmada");
                }
                if (currentStatus != OnsiteVisitStatus.PENDIENTE_CLIENTE) {
                    throw new BusinessException("La propuesta de visita previa esta pendiente de confirmacion por el prestador");
                }

                String resolvedAddress = firstNonBlank(request.addressLine(), booking.getAddressLine());
                String resolvedCity = firstNonBlank(request.city(), booking.getCity());
                if (resolvedAddress == null || resolvedCity == null) {
                    throw new BusinessException("Indica la direccion y ciudad de tu domicilio para confirmar la visita previa");
                }

                LocalDateTime targetStart = booking.getOnsiteVisitProposedAt() != null
                        ? booking.getOnsiteVisitProposedAt()
                        : booking.getScheduledAt();
                if (targetStart == null) {
                    throw new BusinessException("No existe una fecha propuesta para confirmar la visita previa");
                }
                LocalDateTime targetEnd = computeScheduledEndAt(booking.getService(), targetStart, true);
                validateProviderSlotAvailable(booking.getProvider().getId(), targetStart, targetEnd, booking.getId());

                booking.setAddressLine(resolvedAddress);
                booking.setCity(resolvedCity);
                booking.setScheduledAt(targetStart);
                booking.setScheduledEndAt(targetEnd);
                booking.setOnsiteVisitProposedAt(targetStart);
                booking.setOnsiteVisitStatus(OnsiteVisitStatus.CONFIRMADA);
                booking.setOnsiteVisitResponseNote(cleanNote);
                booking.setUpdatedBy(clientUser);
                booking = bookingRepository.save(booking);

                String noteSuffix = cleanNote != null ? " (" + cleanNote + ")" : "";
                recordHistory(booking, BookingStatus.SOLICITADO, BookingStatus.SOLICITADO, clientUser,
                        "Cliente confirmo visita previa de evaluacion para el "
                                + targetStart.format(SCHEDULE_FORMATTER) + " en " + resolvedAddress + ", " + resolvedCity + noteSuffix);
                postOnsiteVisitChatMessage(booking, clientUser,
                        "✅ Confirme la visita previa de evaluacion para el " + targetStart.format(SCHEDULE_FORMATTER)
                                + (cleanNote != null ? ". Nota: " + cleanNote : "")
                                + ". El Gafete Digital de Seguridad y el PIN de Visita Previa ya estan disponibles.");

                Booking savedBooking = booking;
                notificationService.notify(
                        savedBooking.getProvider().getUser(), savedBooking, "BOOKING_ONSITE_VISIT_ACCEPTED",
                        "Visita previa confirmada por el cliente",
                        savedBooking.getClient().getFirstName() + " confirmo la visita de evaluacion para el "
                                + targetStart.format(SCHEDULE_FORMATTER) + " (folio " + savedBooking.getFolio()
                                + "). Tu Gafete Digital y PIN de Visita Previa ya estan disponibles.",
                        "/prestador/contrataciones/" + savedBooking.getId());
            }
            case "PROPOSE_RESCHEDULE" -> {
                if (currentStatus == OnsiteVisitStatus.RECHAZADA || currentStatus == OnsiteVisitStatus.NINGUNA) {
                    throw new BusinessException("No hay una visita previa activa para modificar su horario");
                }
                validateMutualChatAgreementForOnsiteVisit(booking.getId());

                LocalDateTime proposedStart = request.proposedScheduledAt();
                if (proposedStart == null || !proposedStart.isAfter(LocalDateTime.now())) {
                    throw new BusinessException("La nueva fecha y hora propuesta para la visita debe ser posterior a la actual");
                }

                String resolvedAddress = firstNonBlank(request.addressLine(), booking.getAddressLine());
                String resolvedCity = firstNonBlank(request.city(), booking.getCity());
                if (resolvedAddress == null || resolvedCity == null) {
                    throw new BusinessException("Indica la direccion y ciudad de tu domicilio junto con el nuevo horario de visita");
                }

                LocalDateTime proposedEnd = computeScheduledEndAt(booking.getService(), proposedStart, true);
                validateProviderSlotAvailable(booking.getProvider().getId(), proposedStart, proposedEnd, booking.getId());

                booking.setAddressLine(resolvedAddress);
                booking.setCity(resolvedCity);
                booking.setOnsiteVisitProposedBy("CLIENT");
                booking.setOnsiteVisitStatus(OnsiteVisitStatus.PENDIENTE_PRESTADOR);
                booking.setOnsiteVisitProposedAt(proposedStart);
                booking.setOnsiteVisitResponseNote(cleanNote);
                booking.setUpdatedBy(clientUser);
                booking = bookingRepository.save(booking);

                String noteSuffix = cleanNote != null ? " (" + cleanNote + ")" : "";
                recordHistory(booking, BookingStatus.SOLICITADO, BookingStatus.SOLICITADO, clientUser,
                        "Cliente propuso modificar fecha/hora de visita previa al "
                                + proposedStart.format(SCHEDULE_FORMATTER) + noteSuffix);
                postOnsiteVisitChatMessage(booking, clientUser,
                        "📅 Propuse ajustar la fecha y hora de la visita previa al " + proposedStart.format(SCHEDULE_FORMATTER)
                                + (cleanNote != null ? ". Nota: " + cleanNote : "")
                                + ". Quedo atento a tu confirmacion.");

                Booking savedBooking = booking;
                notificationService.notify(
                        savedBooking.getProvider().getUser(), savedBooking, "BOOKING_ONSITE_VISIT_RESCHEDULE_PROPOSED",
                        "Cliente propuso nuevo horario para la visita previa",
                        savedBooking.getClient().getFirstName() + " propuso cambiar la visita de evaluacion al "
                                + proposedStart.format(SCHEDULE_FORMATTER) + " (folio " + savedBooking.getFolio()
                                + "). Confirma o responde en el chat.",
                        "/prestador/contrataciones/" + savedBooking.getId());
            }
            case "REJECT" -> {
                booking.setRequiresOnsiteVisit(false);
                booking.setOnsiteVisitStatus(OnsiteVisitStatus.RECHAZADA);
                booking.setOnsiteVisitProposedAt(null);
                booking.setOnsiteVisitResponseNote(cleanNote);
                booking.setScheduledAt(null);
                booking.setScheduledEndAt(null);
                booking.setUpdatedBy(clientUser);
                booking = bookingRepository.save(booking);

                String noteSuffix = cleanNote != null ? " (" + cleanNote + ")" : "";
                recordHistory(booking, BookingStatus.SOLICITADO, BookingStatus.SOLICITADO, clientUser,
                        "Cliente rechazo la propuesta de visita previa en sitio" + noteSuffix);
                postOnsiteVisitChatMessage(booking, clientUser,
                        "✕ Decline la visita previa en sitio" + (cleanNote != null ? ". Motivo: " + cleanNote : "."));

                Booking savedBooking = booking;
                notificationService.notify(
                        savedBooking.getProvider().getUser(), savedBooking, "BOOKING_ONSITE_VISIT_REJECTED",
                        "Visita previa declinada por el cliente",
                        savedBooking.getClient().getFirstName() + " declino la visita previa en sitio (folio "
                                + savedBooking.getFolio() + "). Puedes cotizar en linea o acordar detalles en el chat.",
                        "/prestador/contrataciones/" + savedBooking.getId());
            }
            default -> throw new BusinessException("Accion invalida sobre la visita previa. Usa ACCEPT, PROPOSE_RESCHEDULE o REJECT");
        }

        return buildDetail(booking);
    }

    @Override
    @Transactional
    public BookingDetailResponse respondOnsiteVisitByProvider(Long id, ProviderOnsiteVisitDecisionRequest request) {
        Booking booking = findOwnedByProvider(id);
        if (booking.getStatus() != BookingStatus.SOLICITADO || !Boolean.TRUE.equals(booking.getRequiresOnsiteVisit())) {
            throw new BusinessException("No hay una solicitud de visita previa activa en esta contratacion");
        }

        String decision = request.decision() != null ? request.decision().trim().toUpperCase() : "";
        String cleanNote = (request.note() != null && !request.note().isBlank()) ? request.note().trim() : null;
        OnsiteVisitStatus currentStatus = resolveEffectiveOnsiteVisitStatus(booking);
        User providerUser = currentUser();

        switch (decision) {
            case "ACCEPT" -> {
                if (currentStatus == OnsiteVisitStatus.CONFIRMADA) {
                    throw new BusinessException("La visita previa de evaluacion ya se encuentra confirmada");
                }
                if (currentStatus != OnsiteVisitStatus.PENDIENTE_PRESTADOR) {
                    throw new BusinessException("No hay una fecha propuesta por el cliente pendiente de confirmacion");
                }

                LocalDateTime targetStart = booking.getOnsiteVisitProposedAt() != null
                        ? booking.getOnsiteVisitProposedAt()
                        : booking.getScheduledAt();
                if (targetStart == null || targetStart.isBefore(LocalDateTime.now().minusMinutes(5))) {
                    throw new BusinessException("La fecha propuesta para la visita previa ya expiro. Propone un nuevo horario al cliente");
                }
                LocalDateTime targetEnd = computeScheduledEndAt(booking.getService(), targetStart, true);
                validateProviderSlotAvailable(booking.getProvider().getId(), targetStart, targetEnd, booking.getId());

                booking.setScheduledAt(targetStart);
                booking.setScheduledEndAt(targetEnd);
                booking.setOnsiteVisitProposedAt(targetStart);
                booking.setOnsiteVisitStatus(OnsiteVisitStatus.CONFIRMADA);
                booking.setOnsiteVisitResponseNote(cleanNote);
                booking.setUpdatedBy(providerUser);
                booking = bookingRepository.save(booking);

                String noteSuffix = cleanNote != null ? " (" + cleanNote + ")" : "";
                recordHistory(booking, BookingStatus.SOLICITADO, BookingStatus.SOLICITADO, providerUser,
                        "Prestador confirmo la fecha y hora de visita previa para el "
                                + targetStart.format(SCHEDULE_FORMATTER) + noteSuffix);
                postOnsiteVisitChatMessage(booking, providerUser,
                        "✅ Confirme la visita previa de evaluacion para el " + targetStart.format(SCHEDULE_FORMATTER)
                                + (cleanNote != null ? ". Nota: " + cleanNote : "")
                                + ". El Gafete Digital de Seguridad y el PIN de Visita Previa ya estan disponibles.");

                Booking savedBooking = booking;
                notificationService.notify(
                        savedBooking.getClient(), savedBooking, "BOOKING_ONSITE_VISIT_CONFIRMED",
                        "Visita previa confirmada por el prestador",
                        savedBooking.getProvider().getBusinessName() + " confirmo la visita de evaluacion para el "
                                + targetStart.format(SCHEDULE_FORMATTER) + " (folio " + savedBooking.getFolio()
                                + "). Ya puedes consultar su Gafete Digital y PIN de Visita Previa antes de abrir la puerta.",
                        "/mis-contrataciones/" + savedBooking.getId());
            }
            case "COUNTER_PROPOSE" -> {
                LocalDateTime proposedStart = request.proposedScheduledAt();
                if (proposedStart == null || !proposedStart.isAfter(LocalDateTime.now())) {
                    throw new BusinessException("La fecha y hora alternativa para la visita debe ser posterior a la actual");
                }
                LocalDateTime proposedEnd = computeScheduledEndAt(booking.getService(), proposedStart, true);
                validateProviderSlotAvailable(booking.getProvider().getId(), proposedStart, proposedEnd, booking.getId());

                booking.setScheduledAt(proposedStart);
                booking.setScheduledEndAt(proposedEnd);
                booking.setOnsiteVisitProposedBy("PROVIDER");
                booking.setOnsiteVisitStatus(OnsiteVisitStatus.PENDIENTE_CLIENTE);
                booking.setOnsiteVisitProposedAt(proposedStart);
                booking.setOnsiteVisitResponseNote(cleanNote);
                booking.setUpdatedBy(providerUser);
                booking = bookingRepository.save(booking);

                String noteSuffix = cleanNote != null ? " (" + cleanNote + ")" : "";
                recordHistory(booking, BookingStatus.SOLICITADO, BookingStatus.SOLICITADO, providerUser,
                        "Prestador propuso nuevo horario para visita previa: "
                                + proposedStart.format(SCHEDULE_FORMATTER) + noteSuffix);
                postOnsiteVisitChatMessage(booking, providerUser,
                        "📅 Propongo realizar la visita previa el " + proposedStart.format(SCHEDULE_FORMATTER)
                                + (cleanNote != null ? ". Nota: " + cleanNote : "")
                                + ". Confirma si te funciona este horario.");

                Booking savedBooking = booking;
                notificationService.notify(
                        savedBooking.getClient(), savedBooking, "BOOKING_ONSITE_VISIT_PROPOSED",
                        "El prestador propuso otro horario para la visita previa",
                        savedBooking.getProvider().getBusinessName() + " propuso realizar la visita de evaluacion el "
                                + proposedStart.format(SCHEDULE_FORMATTER) + " (folio " + savedBooking.getFolio()
                                + "). Acepta o responde en el chat.",
                        "/mis-contrataciones/" + savedBooking.getId());
            }
            default -> throw new BusinessException("Accion invalida sobre la visita previa. Usa ACCEPT o COUNTER_PROPOSE");
        }

        return buildDetail(booking);
    }

    private OnsiteVisitStatus resolveEffectiveOnsiteVisitStatus(Booking booking) {
        if (booking.getOnsiteVisitStatus() != null && booking.getOnsiteVisitStatus() != OnsiteVisitStatus.NINGUNA) {
            return booking.getOnsiteVisitStatus();
        }
        if (Boolean.TRUE.equals(booking.getRequiresOnsiteVisit())) {
            return "PROVIDER".equalsIgnoreCase(booking.getOnsiteVisitProposedBy())
                    ? OnsiteVisitStatus.PENDIENTE_CLIENTE
                    : OnsiteVisitStatus.PENDIENTE_PRESTADOR;
        }
        return OnsiteVisitStatus.NINGUNA;
    }

    private void validateMutualChatAgreementForOnsiteVisit(Long bookingId) {
        if (messageRepository == null) {
            return;
        }
        boolean clientSpoke = messageRepository.existsByBooking_IdAndSenderRole(bookingId, RoleName.CLIENT.name());
        boolean providerSpoke = messageRepository.existsByBooking_IdAndSenderRole(bookingId, RoleName.PROVIDER.name());
        if (!clientSpoke || !providerSpoke) {
            throw new BusinessException(
                    "Para modificar la fecha y hora de la visita previa, primero ponte de acuerdo con el prestador en el chat de la contratacion");
        }
    }

    private void postOnsiteVisitChatMessage(Booking booking, User sender, String rawText) {
        if (messageRepository == null || sender == null || rawText == null || rawText.isBlank()) {
            return;
        }
        boolean shouldFilter = PRE_CONFIRMATION_STATUSES.contains(booking.getStatus());
        ContactLeakSanitizer.SanitizedResult sanitized = shouldFilter
                ? ContactLeakSanitizer.sanitize(rawText.trim())
                : new ContactLeakSanitizer.SanitizedResult(rawText.trim(), false);
        String senderRole = sender.getRole() != null ? sender.getRole().getName().name() : RoleName.CLIENT.name();

        BookingMessage saved = messageRepository.save(BookingMessage.builder()
                .booking(booking)
                .sender(sender)
                .senderRole(senderRole)
                .content(sanitized.content())
                .wasFiltered(sanitized.wasFiltered())
                .build());
        if (saved == null) {
            return;
        }
        BookingMessageResponse responseDto = bookingMapper.toMessageResponse(saved);
        Long clientId = booking.getClient() != null ? booking.getClient().getId() : null;
        Long providerUserId = (booking.getProvider() != null && booking.getProvider().getUser() != null)
                ? booking.getProvider().getUser().getId()
                : null;
        Long senderId = sender.getId();
        AfterCommitRunner.run(() -> pushChatMessageRealtime(clientId, providerUserId, senderId, responseDto));
    }

    private static String firstNonBlank(String primary, String fallback) {
        if (primary != null && !primary.isBlank()) {
            return primary.trim();
        }
        if (fallback != null && !fallback.isBlank()) {
            return fallback.trim();
        }
        return null;
    }

    @Override
    @Transactional
    public BookingDetailResponse acceptQuote(Long id, AcceptQuoteRequest request) {
        Booking booking = findOwnedByClient(id);
        if (booking.getStatus() != BookingStatus.COTIZADO) {
            throw new BusinessException("No hay una cotizacion pendiente de respuesta");
        }

        // Este es el momento en que por fin se sabe la direccion real (no se pidio al
        // solicitar, ver create(), salvo cuando hubo visita de levantamiento en sitio):
        // a domicilio del cliente, o recoge en el sitio del prestador.
        if (request.getDeliveryMethod() == DeliveryMethod.DOMICILIO) {
            String resolvedAddress = (request.getAddressLine() != null && !request.getAddressLine().isBlank())
                    ? request.getAddressLine()
                    : booking.getAddressLine();
            String resolvedCity = (request.getCity() != null && !request.getCity().isBlank())
                    ? request.getCity()
                    : booking.getCity();

            if (resolvedAddress == null || resolvedAddress.isBlank()) {
                throw new BusinessException("Indica la direccion donde se entregaria el trabajo");
            }
            if (resolvedCity == null || resolvedCity.isBlank()) {
                throw new BusinessException("Indica la ciudad donde se entregaria el trabajo");
            }
            booking.setAddressLine(resolvedAddress);
            booking.setCity(resolvedCity);
        } else {
            booking.setAddressLine("Recoge en el sitio del prestador");
            booking.setCity(booking.getProvider().getCity());
        }

        BookingStatus previous = booking.getStatus();
        booking.setAgreedPrice(booking.getQuoteTotal());

        if (request.getScheduledAt() != null) {
            if (!request.getScheduledAt().isAfter(LocalDateTime.now())) {
                throw new BusinessException("La fecha y hora de la visita debe ser posterior a la actual");
            }
            LocalDateTime end = computeScheduledEndAt(booking.getService(), request.getScheduledAt(), false);
            validateProviderSlotAvailable(booking.getProvider().getId(), request.getScheduledAt(), end, booking.getId());
            booking.setScheduledAt(request.getScheduledAt());
            booking.setScheduledEndAt(end);
        } else if (booking.getScheduledAt() != null && booking.getScheduledAt().toLocalTime().getHour() != 0) {
            booking.setScheduledEndAt(computeScheduledEndAt(booking.getService(), booking.getScheduledAt(), false));
        } else if (booking.getEstimatedDeliveryDate() != null) {
            LocalDateTime start = booking.getEstimatedDeliveryDate().atTime(9, 0);
            booking.setScheduledAt(start);
            booking.setScheduledEndAt(computeScheduledEndAt(booking.getService(), start, false));
        }
        booking.setStatus(BookingStatus.COTIZACION_ACEPTADA);
        booking.setUpdatedBy(currentUser());
        booking = bookingRepository.save(booking);
        recordHistory(booking, previous, BookingStatus.COTIZACION_ACEPTADA, currentUser(), "Cliente acepto la cotizacion");

        Booking savedBooking = booking;
        User providerUser = savedBooking.getProvider().getUser();
        String providerEmail = providerUser.getEmail();
        String folio = savedBooking.getFolio();
        notificationService.notify(providerUser, savedBooking, "BOOKING_QUOTE_ACCEPTED",
                "El cliente acepto tu cotizacion",
                savedBooking.getClient().getFirstName() + " " + savedBooking.getClient().getLastName()
                        + " acepto tu cotizacion de " + savedBooking.getQuoteTotal() + ", confirma para agendar la visita (folio " + folio + ")",
                "/prestador/contrataciones/" + savedBooking.getId());
        AfterCommitRunner.run(() -> emailService.sendBookingStatusNotification(providerEmail, folio, "COTIZACION_ACEPTADA"));

        return buildDetail(booking);
    }

    @Override
    @Transactional
    public BookingDetailResponse requestQuoteRevision(Long id, QuoteRevisionRequest request) {
        Booking booking = findOwnedByClient(id);
        if (booking.getStatus() != BookingStatus.COTIZADO) {
            throw new BusinessException("Solo puedes solicitar un ajuste cuando hay una cotizacion pendiente de respuesta");
        }
        String note = request != null && request.revisionNote() != null ? request.revisionNote().trim() : "";
        if (note.isEmpty()) {
            throw new BusinessException("Explica que ajuste o cambio necesitas en la cotizacion");
        }

        BookingStatus previous = booking.getStatus();
        booking.setQuoteRevisionNote(note);
        booking.setStatus(BookingStatus.SOLICITADO);
        booking.setUpdatedBy(currentUser());
        booking = bookingRepository.save(booking);
        recordHistory(booking, previous, BookingStatus.SOLICITADO, currentUser(),
                "Cliente solicito ajuste en la cotizacion: " + note);

        Booking savedBooking = booking;
        User providerUser = savedBooking.getProvider().getUser();
        String folio = savedBooking.getFolio();
        notificationService.notify(
                providerUser,
                savedBooking,
                "BOOKING_QUOTE_REVISION_REQUESTED",
                "El cliente solicito ajustar tu cotizacion",
                savedBooking.getClient().getFirstName() + " " + savedBooking.getClient().getLastName()
                        + " pidio revisar la cotizacion del folio " + folio + ": \"" + note + "\"",
                "/prestador/contrataciones/" + savedBooking.getId() + "/cotizar");

        return buildDetail(booking);
    }

    @Override
    @Transactional
    public BookingDetailResponse rejectQuote(Long id, String reason) {
        Booking booking = findOwnedByClient(id);
        if (booking.getStatus() != BookingStatus.COTIZADO) {
            throw new BusinessException("No hay una cotizacion pendiente de respuesta");
        }
        BookingStatus previous = booking.getStatus();
        booking.setStatus(BookingStatus.RECHAZADO);
        booking.setCancelledReason(reason);
        booking.setUpdatedBy(currentUser());
        booking = bookingRepository.save(booking);
        recordHistory(booking, previous, BookingStatus.RECHAZADO, currentUser(), "Cliente rechazo la cotizacion" + (reason != null ? ": " + reason : ""));

        Booking savedBooking = booking;
        User providerUser = savedBooking.getProvider().getUser();
        String providerEmail = providerUser.getEmail();
        String folio = savedBooking.getFolio();
        notificationService.notify(providerUser, savedBooking, "BOOKING_QUOTE_REJECTED",
                "El cliente rechazo tu cotizacion",
                savedBooking.getClient().getFirstName() + " " + savedBooking.getClient().getLastName()
                        + " rechazo tu cotizacion (folio " + folio + ")"
                        + (reason != null && !reason.isBlank() ? ": " + reason : ""),
                "/prestador/contrataciones/" + savedBooking.getId());
        AfterCommitRunner.run(() -> emailService.sendBookingStatusNotification(providerEmail, folio, "RECHAZADO"));

        return buildDetail(booking);
    }

    private String titleForStatus(BookingStatus status) {
        return switch (status) {
            case COTIZADO -> "Recibiste una cotizacion";
            case ACEPTADO -> "Tu solicitud fue aceptada";
            case RECHAZADO -> "Tu solicitud fue rechazada";
            case EN_PROCESO -> "Tu servicio esta en proceso";
            case CONCLUIDO -> "El prestador concluyo el servicio";
            case EN_DISPUTA -> "Contratacion en disputa (mediacion)";
            case CANCELADO -> "Tu contratacion fue cancelada";
            default -> "Actualizacion de tu contratacion";
        };
    }

    private String bodyForStatus(BookingStatus status, Booking booking) {
        String provider = booking.getProvider().getBusinessName();
        return switch (status) {
            case COTIZADO -> provider + " envio una cotizacion de " + booking.getQuoteTotal() + " para tu solicitud (folio " + booking.getFolio() + ")";
            case ACEPTADO -> provider + " acepto tu solicitud (folio " + booking.getFolio() + ")";
            case RECHAZADO -> provider + " rechazo tu solicitud (folio " + booking.getFolio() + ")";
            case EN_PROCESO -> provider + " comenzo a trabajar en tu servicio (folio " + booking.getFolio() + ")";
            case CONCLUIDO -> provider + " marco como concluido tu servicio, valida el trabajo para liberar el pago (folio " + booking.getFolio() + ")";
            case EN_DISPUTA -> "El folio " + booking.getFolio() + " se encuentra en mediacion por Soporte NexJob";
            case CANCELADO -> provider + " cancelo tu contratacion (folio " + booking.getFolio() + ")";
            default -> "Folio " + booking.getFolio();
        };
    }

    @Override
    @Transactional
    public BookingDetailResponse addEvidence(Long id, MultipartFile file, String description) {
        return addEvidence(id, file, description, EvidenceStage.DESPUES);
    }

    @Override
    @Transactional
    public BookingDetailResponse addEvidence(Long id, MultipartFile file, String description, EvidenceStage stage) {
        Booking booking = findOwnedByProvider(id);
        if (booking.getStatus() != BookingStatus.EN_PROCESO && booking.getStatus() != BookingStatus.EN_DISPUTA) {
            throw new BusinessException("Solo puedes subir evidencias mientras el servicio esta en proceso o en mediacion de disputa");
        }
        String url = fileStorageService.store(file, "evidences");
        EvidenceStage effectiveStage = stage != null ? stage : EvidenceStage.DESPUES;
        evidenceRepository.save(BookingEvidence.builder()
                .booking(booking)
                .url(url)
                .description(description)
                .stage(effectiveStage)
                .createdBy(currentUser())
                .build());
        notificationService.notify(
                booking.getClient(),
                booking,
                "BOOKING_EVIDENCE_ADDED",
                "Nueva evidencia fotografica en tu servicio",
                booking.getProvider().getBusinessName() + " subio una fotografia de evidencia (" + effectiveStage.name()
                        + ") en el folio " + booking.getFolio(),
                "/mis-contrataciones/" + booking.getId());
        return buildDetail(booking);
    }

    @Override
    @Transactional(readOnly = true)
    public ProviderDashboardResponse getProviderDashboard() {
        Long providerId = myProvider().getId();
        long solicitados = bookingRepository.countByProvider_IdAndStatus(providerId, BookingStatus.SOLICITADO);
        long porHacer = bookingRepository.countByProvider_IdAndStatus(providerId, BookingStatus.ACEPTADO);
        long enProceso = bookingRepository.countByProvider_IdAndStatus(providerId, BookingStatus.EN_PROCESO);
        long concluidos = bookingRepository.countByProvider_IdAndStatus(providerId, BookingStatus.CONCLUIDO)
                + bookingRepository.countByProvider_IdAndStatus(providerId, BookingStatus.APROBADO);

        List<Booking> allBookings = bookingRepository.findByProvider_IdOrderByScheduledAtAsc(providerId);
        List<BookingSummaryResponse> proximas = allBookings.stream()
                .filter(b -> b.getStatus() == BookingStatus.ACEPTADO || b.getStatus() == BookingStatus.EN_PROCESO
                        || (b.getStatus() == BookingStatus.SOLICITADO && Boolean.TRUE.equals(b.getRequiresOnsiteVisit())))
                .filter(b -> b.getScheduledAt() != null && b.getScheduledAt().isAfter(LocalDateTime.now()))
                .limit(5)
                .map(bookingMapper::toSummary)
                .toList();

        BigDecimal escrowAmount = allBookings.stream()
                .filter(b -> b.getStatus() == BookingStatus.ACEPTADO
                        || b.getStatus() == BookingStatus.EN_PROCESO
                        || b.getStatus() == BookingStatus.CONCLUIDO
                        || b.getStatus() == BookingStatus.EN_DISPUTA)
                .map(b -> b.getAgreedPrice() != null ? b.getAgreedPrice() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<Payment> releasedPayments = paymentRepository != null
                ? paymentRepository.findByBooking_Provider_IdAndStatusOrderByReleasedAtDesc(providerId, PaymentStatus.LIBERADO)
                : List.of();

        BigDecimal grossReleased = BigDecimal.ZERO;
        BigDecimal totalCommission = BigDecimal.ZERO;
        BigDecimal netEarnings = BigDecimal.ZERO;
        BigDecimal commissionPercent = resolveCommissionPercent();

        if (releasedPayments != null) {
            for (Payment p : releasedPayments) {
                BigDecimal amount = p.getAmount() != null ? p.getAmount() : BigDecimal.ZERO;
                BigDecimal comm = p.getCommissionAmount();
                BigDecimal net = p.getProviderNetAmount();
                if (comm == null || net == null || (comm.compareTo(BigDecimal.ZERO) == 0 && net.compareTo(BigDecimal.ZERO) == 0 && amount.compareTo(BigDecimal.ZERO) > 0)) {
                    PaymentSplit s = computePaymentSplit(amount);
                    comm = s.commissionAmount();
                    net = s.providerNetAmount();
                }
                grossReleased = grossReleased.add(amount);
                totalCommission = totalCommission.add(comm);
                netEarnings = netEarnings.add(net);
            }
        }

        return ProviderDashboardResponse.builder()
                .solicitados(solicitados).porHacer(porHacer).enProceso(enProceso).concluidos(concluidos)
                .proximasVisitas(proximas)
                .escrowAmount(escrowAmount)
                .grossReleasedAmount(grossReleased)
                .totalCommissionAmount(totalCommission)
                .netEarningsAmount(netEarnings)
                .commissionPercent(commissionPercent)
                .build();
    }

    // ── Admin ────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public Page<BookingSummaryResponse> adminList(BookingStatus status, String q, LocalDateTime dateFrom,
                                                   LocalDateTime dateTo, Pageable pageable) {
        String like = (q == null || q.isBlank()) ? null : "%" + q.trim().toLowerCase() + "%";
        return bookingRepository.findAll(BookingSpecifications.search(status, like, dateFrom, dateTo), pageable)
                .map(bookingMapper::toSummary);
    }

    @Override
    @Transactional(readOnly = true)
    public BookingDetailResponse adminGetDetail(Long id) {
        return buildDetail(bookingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Contratacion no encontrada: " + id)));
    }

    @Override
    @Transactional
    public BookingDetailResponse adminResolveDispute(Long id, DisputeResolutionRequest request) {
        Booking booking = bookingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Contratacion no encontrada: " + id));

        if (booking.getStatus() != BookingStatus.EN_DISPUTA) {
            throw new BusinessException("Solo se puede resolver una contratacion que este en estado EN_DISPUTA");
        }

        User admin = currentUser();
        DisputeResolutionOutcome outcome = request.resolution();
        String note = request.resolutionNote().trim();
        LocalDateTime now = LocalDateTime.now();

        BookingStatus previous = booking.getStatus();
        BookingStatus finalStatus;
        String historyNote;

        if (outcome == DisputeResolutionOutcome.FAVOR_PRESTADOR) {
            finalStatus = BookingStatus.APROBADO;
            releasePaymentOnMediation(booking, booking.getAgreedPrice(), admin, now);
            historyNote = "Disputa resuelta por Admin a favor del prestador (pago liberado 100%): " + note;
        } else if (outcome == DisputeResolutionOutcome.ACUERDO_PARCIAL) {
            BigDecimal adjusted = request.adjustedAmount();
            if (adjusted == null || adjusted.compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessException("En un acuerdo parcial debes indicar un monto ajustado mayor a $0 MXN");
            }
            if (booking.getAgreedPrice() != null && adjusted.compareTo(booking.getAgreedPrice()) > 0) {
                throw new BusinessException("El monto ajustado no puede exceder el precio acordado original ($" + booking.getAgreedPrice() + " MXN)");
            }
            booking.setAgreedPrice(adjusted);
            finalStatus = BookingStatus.APROBADO;
            releasePaymentOnMediation(booking, adjusted, admin, now);
            historyNote = "Disputa resuelta por Admin con acuerdo parcial ($" + adjusted + " MXN liberados): " + note;
        } else {
            // FAVOR_CLIENTE
            finalStatus = BookingStatus.CANCELADO;
            booking.setCancelledReason("Disputa resuelta a favor del cliente: " + note);
            historyNote = "Disputa resuelta por Admin a favor del cliente (contratacion cancelada sin cobro): " + note;
        }

        booking.setStatus(finalStatus);
        booking.setDisputeResolutionNote(note);
        booking.setDisputeResolvedAt(now);
        booking.setUpdatedBy(admin);
        booking = bookingRepository.save(booking);

        recordHistory(booking, previous, finalStatus, admin, historyNote);

        // Cerrar tickets de soporte asociados a esta contratacion
        List<SupportTicket> linkedTickets = supportTicketRepository.findByBooking_Id(booking.getId());
        for (SupportTicket t : linkedTickets) {
            if (t.getStatus() != TicketStatus.RESUELTO && t.getStatus() != TicketStatus.CERRADO) {
                t.setStatus(TicketStatus.RESUELTO);
                t.setAdminResponse("Resuelto en consola de mediacion (" + outcome.name() + "): " + note);
                t.setResolvedAt(now);
                t.setResolvedBy(admin);
                supportTicketRepository.save(t);
            }
        }

        Booking savedBooking = booking;
        String clientEmail = savedBooking.getClient().getEmail();
        String providerEmail = savedBooking.getProvider().getUser().getEmail();
        String folio = savedBooking.getFolio();

        notificationService.notify(
                savedBooking.getClient(),
                savedBooking,
                "BOOKING_DISPUTE_RESOLVED",
                "Resolucion de disputa (" + folio + ")",
                "Soporte NexJob emitio el dictamen de tu disputa: " + note,
                "/mis-contrataciones/" + savedBooking.getId());

        notificationService.notify(
                savedBooking.getProvider().getUser(),
                savedBooking,
                "BOOKING_DISPUTE_RESOLVED",
                "Resolucion de disputa (" + folio + ")",
                "Soporte NexJob emitio el dictamen de la disputa: " + note,
                "/prestador/contrataciones/" + savedBooking.getId());

        AfterCommitRunner.run(() -> {
            emailService.sendBookingStatusNotification(clientEmail, folio, finalStatus.name());
            emailService.sendBookingStatusNotification(providerEmail, folio, finalStatus.name());
        });

        return buildDetail(booking);
    }

    private record PaymentSplit(
            BigDecimal commissionPercent,
            BigDecimal commissionAmount,
            BigDecimal providerNetAmount,
            String payoutReference
    ) {}

    private BigDecimal resolveCommissionPercent() {
        if (platformConfigRepository != null) {
            List<PlatformConfig> configs = platformConfigRepository.findAll();
            if (configs != null && !configs.isEmpty() && configs.get(0).getCommissionPercent() != null) {
                return configs.get(0).getCommissionPercent();
            }
        }
        return new BigDecimal("12.00");
    }

    private PaymentSplit computePaymentSplit(BigDecimal grossAmount) {
        BigDecimal safeGross = grossAmount != null ? grossAmount : BigDecimal.ZERO;
        BigDecimal rate = resolveCommissionPercent();
        BigDecimal commission = safeGross.multiply(rate)
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        BigDecimal net = safeGross.subtract(commission).max(BigDecimal.ZERO);
        String ref = "SPEI-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        return new PaymentSplit(rate, commission, net, ref);
    }

    private void releasePaymentOnMediation(Booking booking, BigDecimal amountToRelease, User admin, LocalDateTime now) {
        PaymentSplit split = computePaymentSplit(amountToRelease);
        Payment existing = paymentRepository.findByBooking_Id(booking.getId()).orElse(null);
        if (existing != null) {
            existing.setAmount(amountToRelease);
            existing.setCommissionAmount(split.commissionAmount());
            existing.setProviderNetAmount(split.providerNetAmount());
            existing.setPayoutReference(split.payoutReference());
            existing.setStatus(PaymentStatus.LIBERADO);
            existing.setReleasedBy(admin);
            existing.setReleasedAt(now);
            paymentRepository.save(existing);
        } else {
            paymentRepository.save(Payment.builder()
                    .booking(booking)
                    .method(booking.getPaymentMethod())
                    .amount(amountToRelease)
                    .commissionAmount(split.commissionAmount())
                    .providerNetAmount(split.providerNetAmount())
                    .payoutReference(split.payoutReference())
                    .status(PaymentStatus.LIBERADO)
                    .transactionId("MED-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase())
                    .releasedBy(admin)
                    .releasedAt(now)
                    .build());
        }
    }

    // ── Helpers ──────────────────────────────────────────────────

    private BookingDetailResponse buildDetail(Booking booking) {
        List<BookingEvidence> evidences = evidenceRepository.findByBooking_IdOrderByCreatedAtAsc(booking.getId());
        var history = historyRepository.findByBooking_IdOrderByChangedAtAsc(booking.getId());
        Payment payment = paymentRepository.findByBooking_Id(booking.getId()).orElse(null);
        Review review = reviewRepository.findByBooking_Id(booking.getId()).orElse(null);
        return bookingMapper.toDetail(booking, evidences, history, payment, review);
    }

    private void recordHistory(Booking booking, BookingStatus previous, BookingStatus newStatus, User actor, String note) {
        historyRepository.save(BookingStatusHistory.builder()
                .booking(booking).previousStatus(previous).newStatus(newStatus).changedBy(actor).note(note)
                .build());
    }

    private String generateFolio() {
        return "NJ-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private String lastFour(String cardNumber) {
        String digits = cardNumber.replaceAll("\\D", "");
        return digits.length() >= 4 ? digits.substring(digits.length() - 4) : digits;
    }

    private Booking findOwnedByClient(Long id) {
        return bookingRepository.findByIdAndClient_Id(id, currentUser().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Contratacion no encontrada: " + id));
    }

    private Booking findOwnedByProvider(Long id) {
        return bookingRepository.findByIdAndProvider_Id(id, myProvider().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Contratacion no encontrada: " + id));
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
