package com.nexjob.platform.service.impl;

import com.nexjob.platform.dto.request.AcceptQuoteRequest;
import com.nexjob.platform.dto.request.BookingMessageRequest;
import com.nexjob.platform.dto.request.BookingQuoteItemRequest;
import com.nexjob.platform.dto.request.BookingQuoteRequest;
import com.nexjob.platform.dto.request.BookingRequest;
import com.nexjob.platform.dto.request.BookingRescheduleRequest;
import com.nexjob.platform.dto.request.DisputeResolutionRequest;
import com.nexjob.platform.dto.request.ExtraChargeDecisionRequest;
import com.nexjob.platform.dto.request.ExtraChargeRequest;
import com.nexjob.platform.dto.request.OnsiteVisitDecisionRequest;
import com.nexjob.platform.dto.request.OnsiteVisitProposalRequest;
import com.nexjob.platform.dto.request.ProviderOnsiteVisitDecisionRequest;
import com.nexjob.platform.dto.request.ProviderQuoteCatalogItemRequest;
import com.nexjob.platform.dto.request.ProviderTimeOffRequest;
import com.nexjob.platform.dto.request.QuoteRevisionRequest;
import com.nexjob.platform.dto.request.QuoteSubmitRequest;
import com.nexjob.platform.dto.request.RescheduleDecisionRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import com.nexjob.platform.dto.response.BookingDetailResponse;
import com.nexjob.platform.dto.response.BookingMessageResponse;
import com.nexjob.platform.dto.response.ProviderTimeOffResponse;
import com.nexjob.platform.entity.Booking;
import com.nexjob.platform.entity.BookingEvidence;
import com.nexjob.platform.entity.BookingMessage;
import com.nexjob.platform.entity.Category;
import com.nexjob.platform.entity.Payment;
import com.nexjob.platform.entity.ProviderProfile;
import com.nexjob.platform.entity.ProviderTimeOff;
import com.nexjob.platform.entity.Role;
import com.nexjob.platform.entity.ServiceOffering;
import com.nexjob.platform.entity.SupportTicket;
import com.nexjob.platform.entity.User;
import com.nexjob.platform.enums.BookingStatus;
import com.nexjob.platform.enums.BookingUrgency;
import com.nexjob.platform.enums.DeliveryMethod;
import com.nexjob.platform.enums.DisputeResolutionOutcome;
import com.nexjob.platform.enums.DurationUnit;
import com.nexjob.platform.enums.EvidenceStage;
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
import com.nexjob.platform.mapper.BookingMapper;
import com.nexjob.platform.mapper.ReviewMapper;
import com.nexjob.platform.payment.PaymentProcessor;
import com.nexjob.platform.payment.PaymentResult;
import com.nexjob.platform.repository.BookingEvidenceRepository;
import com.nexjob.platform.repository.BookingMessageRepository;
import com.nexjob.platform.repository.BookingRepository;
import com.nexjob.platform.repository.BookingStatusHistoryRepository;
import com.nexjob.platform.repository.PaymentRepository;
import com.nexjob.platform.repository.ProviderProfileRepository;
import com.nexjob.platform.repository.ProviderTimeOffRepository;
import com.nexjob.platform.repository.ReviewRepository;
import com.nexjob.platform.repository.ServiceOfferingRepository;
import com.nexjob.platform.repository.SupportTicketRepository;
import com.nexjob.platform.service.EmailService;
import com.nexjob.platform.service.FileStorageService;
import com.nexjob.platform.service.NotificationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingServiceImplTest {

    @Mock private BookingRepository bookingRepository;
    @Mock private BookingMessageRepository messageRepository;
    @Mock private ServiceOfferingRepository serviceOfferingRepository;
    @Mock private ProviderProfileRepository providerProfileRepository;
    @Mock private ProviderTimeOffRepository providerTimeOffRepository;
    @Mock private BookingStatusHistoryRepository historyRepository;
    @Mock private BookingEvidenceRepository evidenceRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private ReviewRepository reviewRepository;
    @Mock private SupportTicketRepository supportTicketRepository;
    @Mock private FileStorageService fileStorageService;
    @Mock private PaymentProcessor paymentProcessor;
    @Mock private EmailService emailService;
    @Mock private NotificationService notificationService;
    @Mock private BookingMapper bookingMapper;
    @Mock private ReviewMapper reviewMapper;

    @InjectMocks
    private BookingServiceImpl bookingService;

    private User clientUser;
    private User providerUser;
    private User adminUser;
    private ProviderProfile providerProfile;
    private ServiceOffering fixedPriceService;
    private ServiceOffering quotePriceService;

    @BeforeEach
    void setUp() {
        clientUser = User.builder()
                .id(10L)
                .email("cliente@test.com")
                .firstName("Juan")
                .lastName("Perez")
                .role(Role.builder().id(1L).name(RoleName.CLIENT).build())
                .build();

        providerUser = User.builder()
                .id(20L)
                .email("prestador@test.com")
                .firstName("Carlos")
                .lastName("Gomez")
                .role(Role.builder().id(2L).name(RoleName.PROVIDER).build())
                .build();

        adminUser = User.builder()
                .id(99L)
                .email("admin@nexjob.mx")
                .firstName("Admin")
                .lastName("Soporte")
                .role(Role.builder().id(3L).name(RoleName.ADMIN).build())
                .build();

        providerProfile = ProviderProfile.builder()
                .id(100L)
                .user(providerUser)
                .businessName("Plomeria Gomez")
                .city("CDMX")
                .build();

        fixedPriceService = ServiceOffering.builder()
                .id(500L)
                .provider(providerProfile)
                .category(Category.builder().id(1L).name("Plomeria").build())
                .title("Reparacion de fuga")
                .price(BigDecimal.valueOf(650))
                .priceType(PriceType.FIJO)
                .isActive(true)
                .build();

        quotePriceService = ServiceOffering.builder()
                .id(501L)
                .provider(providerProfile)
                .category(Category.builder().id(2L).name("Albanileria").build())
                .title("Remodelacion de muro")
                .price(BigDecimal.ZERO)
                .priceType(PriceType.COTIZACION)
                .isActive(true)
                .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(User user) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities())
        );
    }

    @Test
    @DisplayName("Impide que un prestador contrate su propio servicio")
    void create_shouldRejectSelfBooking() {
        authenticateAs(providerUser);
        when(serviceOfferingRepository.findByIdAndIsActiveTrue(500L)).thenReturn(Optional.of(fixedPriceService));

        BookingRequest request = new BookingRequest();
        request.setServiceId(500L);
        request.setAddressLine("Av. Reforma 123");
        request.setCity("CDMX");
        request.setScheduledAt(LocalDateTime.now().plusDays(1));
        request.setPaymentMethod(PaymentMethod.EFECTIVO);
        request.setUrgency(BookingUrgency.PROGRAMADO);

        assertThatThrownBy(() -> bookingService.create(request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("No puedes contratar tu propio servicio");
    }

    @Test
    @DisplayName("Visita de levantamiento en sitio: exige direccion, ciudad y fecha cuando requiresOnsiteVisit=true en servicio COTIZACION")
    void create_shouldValidateAddressAndScheduleWhenOnsiteVisitRequested() {
        authenticateAs(clientUser);
        when(serviceOfferingRepository.findByIdAndIsActiveTrue(501L)).thenReturn(Optional.of(quotePriceService));

        BookingRequest missingAddress = new BookingRequest();
        missingAddress.setServiceId(501L);
        missingAddress.setRequiresOnsiteVisit(true);
        missingAddress.setPaymentMethod(PaymentMethod.EFECTIVO);
        missingAddress.setUrgency(BookingUrgency.PROGRAMADO);

        assertThatThrownBy(() -> bookingService.create(missingAddress))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("La direccion de la visita es obligatoria");
    }

    @Test
    @DisplayName("Tablero Kanban: impide pasar a CONCLUIDO si no hay evidencias cargadas")
    void updateStatus_shouldRequireEvidenceBeforeConcluido() {
        authenticateAs(providerUser);
        when(providerProfileRepository.findByUser_Id(20L)).thenReturn(Optional.of(providerProfile));

        Booking booking = Booking.builder()
                .id(1L)
                .folio("NJ-12345678")
                .client(clientUser)
                .provider(providerProfile)
                .service(fixedPriceService)
                .status(BookingStatus.EN_PROCESO)
                .build();
        when(bookingRepository.findByIdAndProvider_Id(1L, 100L)).thenReturn(Optional.of(booking));
        when(evidenceRepository.findByBooking_IdOrderByCreatedAtAsc(1L)).thenReturn(List.of());

        assertThatThrownBy(() -> bookingService.updateStatus(1L, BookingStatus.CONCLUIDO, "Trabajo listo"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Sube al menos una evidencia antes de marcar el servicio como concluido");

        verify(bookingRepository, never()).save(any());
    }

    @Test
    @DisplayName("Tablero Kanban: impide pasar a CONCLUIDO mientras exista un cargo adicional PENDIENTE de autorizar")
    void updateStatus_shouldBlockConcluidoWhenExtraChargeIsPending() {
        authenticateAs(providerUser);
        when(providerProfileRepository.findByUser_Id(20L)).thenReturn(Optional.of(providerProfile));

        Booking booking = Booking.builder()
                .id(1L)
                .folio("NJ-12345678")
                .client(clientUser)
                .provider(providerProfile)
                .service(fixedPriceService)
                .status(BookingStatus.EN_PROCESO)
                .extraChargeAmount(BigDecimal.valueOf(350))
                .extraChargeReason("Pastilla termomagnetica y cable calibre 10")
                .extraChargeStatus(ExtraChargeStatus.PENDIENTE)
                .build();
        when(bookingRepository.findByIdAndProvider_Id(1L, 100L)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> bookingService.updateStatus(1L, BookingStatus.CONCLUIDO, "Trabajo listo"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Hay un cargo adicional pendiente de respuesta del cliente");

        verify(bookingRepository, never()).save(any());
    }

    @Test
    @DisplayName("Tablero Kanban: permite pasar a CONCLUIDO cuando existe al menos una evidencia")
    void updateStatus_shouldAllowConcluidoWhenEvidenceExists() {
        authenticateAs(providerUser);
        when(providerProfileRepository.findByUser_Id(20L)).thenReturn(Optional.of(providerProfile));

        Booking booking = Booking.builder()
                .id(1L)
                .folio("NJ-12345678")
                .client(clientUser)
                .provider(providerProfile)
                .service(fixedPriceService)
                .status(BookingStatus.EN_PROCESO)
                .build();
        when(bookingRepository.findByIdAndProvider_Id(1L, 100L)).thenReturn(Optional.of(booking));
        when(evidenceRepository.findByBooking_IdOrderByCreatedAtAsc(1L))
                .thenReturn(List.of(BookingEvidence.builder().id(1L).url("/uploads/evidences/foto.jpg").build()));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));
        when(bookingMapper.toDetail(any(), anyList(), anyList(), any(), any()))
                .thenReturn(BookingDetailResponse.builder().id(1L).status("CONCLUIDO").build());

        BookingDetailResponse response = bookingService.updateStatus(1L, BookingStatus.CONCLUIDO, "Listo");

        assertThat(response.getStatus()).isEqualTo("CONCLUIDO");
        verify(emailService).sendBookingStatusNotification("cliente@test.com", "NJ-12345678", "CONCLUIDO");
    }

    @Test
    @DisplayName("Partida adicional en sitio: cuando el cliente aprueba el cargo extra, suma el monto a agreedPrice")
    void respondExtraCharge_shouldIncrementAgreedPriceWhenApproved() {
        authenticateAs(clientUser);
        Booking booking = Booking.builder()
                .id(1L)
                .folio("NJ-12345678")
                .client(clientUser)
                .provider(providerProfile)
                .service(fixedPriceService)
                .agreedPrice(BigDecimal.valueOf(650))
                .extraChargeAmount(BigDecimal.valueOf(350))
                .extraChargeReason("Tuberias adicionales")
                .extraChargeStatus(ExtraChargeStatus.PENDIENTE)
                .status(BookingStatus.EN_PROCESO)
                .build();

        when(bookingRepository.findByIdAndClient_Id(1L, 10L)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));
        when(bookingMapper.toDetail(any(), anyList(), anyList(), any(), any()))
                .thenReturn(BookingDetailResponse.builder().id(1L).agreedPrice(BigDecimal.valueOf(1000)).extraChargeStatus("APROBADO").build());

        ExtraChargeDecisionRequest decision = new ExtraChargeDecisionRequest();
        decision.setApproved(true);
        decision.setNote("De acuerdo con el material extra");

        bookingService.respondExtraCharge(1L, decision);

        assertThat(booking.getAgreedPrice()).isEqualByComparingTo("1000");
        assertThat(booking.getExtraChargeStatus()).isEqualTo(ExtraChargeStatus.APROBADO);
    }

    @Test
    @DisplayName("Partida adicional en sitio: prestador registra solicitud de cargo extra y cambia estado a PENDIENTE")
    void requestExtraCharge_shouldMarkExtraChargePending() {
        authenticateAs(providerUser);
        when(providerProfileRepository.findByUser_Id(20L)).thenReturn(Optional.of(providerProfile));

        Booking booking = Booking.builder()
                .id(1L)
                .folio("NJ-12345678")
                .client(clientUser)
                .provider(providerProfile)
                .service(fixedPriceService)
                .agreedPrice(BigDecimal.valueOf(650))
                .extraChargeStatus(ExtraChargeStatus.NINGUNO)
                .status(BookingStatus.EN_PROCESO)
                .build();

        when(bookingRepository.findByIdAndProvider_Id(1L, 100L)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));
        when(bookingMapper.toDetail(any(), anyList(), anyList(), any(), any()))
                .thenReturn(BookingDetailResponse.builder().id(1L).extraChargeStatus("PENDIENTE").build());

        ExtraChargeRequest req = new ExtraChargeRequest();
        req.setAmount(BigDecimal.valueOf(450));
        req.setReason("Centro de carga y pastilla de 20A");

        bookingService.requestExtraCharge(1L, req);

        assertThat(booking.getExtraChargeStatus()).isEqualTo(ExtraChargeStatus.PENDIENTE);
        assertThat(booking.getExtraChargeAmount()).isEqualByComparingTo("450");
        assertThat(booking.getExtraChargeReason()).isEqualTo("Centro de carga y pastilla de 20A");
    }

    @Test
    @DisplayName("Liberacion de pago con tarjeta rechazada lanza PaymentException y registra el intento")
    void approveAndReleasePayment_shouldThrowPaymentExceptionWhenCardDeclined() {
        authenticateAs(clientUser);
        Booking booking = Booking.builder()
                .id(1L)
                .folio("NJ-12345678")
                .client(clientUser)
                .provider(providerProfile)
                .service(fixedPriceService)
                .agreedPrice(BigDecimal.valueOf(650))
                .paymentMethod(PaymentMethod.TARJETA)
                .status(BookingStatus.CONCLUIDO)
                .build();

        when(bookingRepository.findByIdAndClient_Id(1L, 10L)).thenReturn(Optional.of(booking));
        when(paymentProcessor.charge("4111222233334445", BigDecimal.valueOf(650)))
                .thenReturn(PaymentResult.builder()
                        .approved(false)
                        .transactionId("tx-declined")
                        .message("Fondos insuficientes")
                        .build());

        assertThatThrownBy(() -> bookingService.approveAndReleasePayment(1L, "4111222233334445", null))
                .isInstanceOf(PaymentException.class)
                .hasMessage("Fondos insuficientes");

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CONCLUIDO);
        verify(paymentRepository).save(any());
    }

    @Test
    @DisplayName("Chat Anti-Bypass: filtra telefonos, correos y enlaces de WhatsApp en etapa previa a ACEPTADO")
    void sendMessage_shouldFilterContactInfoInPreConfirmationStatus() {
        authenticateAs(clientUser);
        Booking booking = Booking.builder()
                .id(1L)
                .folio("NJ-12345678")
                .client(clientUser)
                .provider(providerProfile)
                .service(fixedPriceService)
                .status(BookingStatus.SOLICITADO)
                .build();

        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));
        when(messageRepository.save(any(BookingMessage.class))).thenAnswer(inv -> inv.getArgument(0));
        when(bookingMapper.toMessageResponse(any(BookingMessage.class))).thenAnswer(inv -> {
            BookingMessage m = inv.getArgument(0);
            return new BookingMessageResponse(1L, 1L, 10L, "Juan Perez", "CLIENT", m.getContent(), m.getWasFiltered(), LocalDateTime.now());
        });

        BookingMessageResponse res = bookingService.sendMessage(
                1L,
                new BookingMessageRequest("Marcame al 55 1234 5678 o escribeme a juan@gmail.com o wa.me/525512345678")
        );

        assertThat(res.wasFiltered()).isTrue();
        assertThat(res.content())
                .doesNotContain("55 1234 5678")
                .doesNotContain("juan@gmail.com")
                .doesNotContain("wa.me")
                .contains("[Dato de contacto oculto hasta confirmar el servicio]");
    }

    @Test
    @DisplayName("Chat Anti-Bypass: permite enviar telefono cuando el servicio ya esta en estado ACEPTADO")
    void sendMessage_shouldNotFilterContactInfoOnceAccepted() {
        authenticateAs(clientUser);
        Booking booking = Booking.builder()
                .id(1L)
                .folio("NJ-12345678")
                .client(clientUser)
                .provider(providerProfile)
                .service(fixedPriceService)
                .status(BookingStatus.ACEPTADO)
                .build();

        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));
        when(messageRepository.save(any(BookingMessage.class))).thenAnswer(inv -> inv.getArgument(0));

        ArgumentCaptor<BookingMessage> captor = ArgumentCaptor.forClass(BookingMessage.class);
        bookingService.sendMessage(1L, new BookingMessageRequest("Estoy en el 5512345678"));

        verify(messageRepository).save(captor.capture());
        assertThat(captor.getValue().getWasFiltered()).isFalse();
        assertThat(captor.getValue().getContent()).isEqualTo("Estoy en el 5512345678");
    }

    @Test
    @DisplayName("Resenas: delega el recalculo de calificacion al query atomico refreshRatingStats en BD")
    void addReview_shouldInvokeAtomicRefreshRatingStats() {
        authenticateAs(clientUser);
        Booking booking = Booking.builder()
                .id(1L)
                .folio("NJ-12345678")
                .client(clientUser)
                .provider(providerProfile)
                .service(fixedPriceService)
                .status(BookingStatus.APROBADO)
                .build();

        when(bookingRepository.findByIdAndClient_Id(1L, 10L)).thenReturn(Optional.of(booking));
        when(reviewRepository.existsByBooking_Id(1L)).thenReturn(false);
        when(reviewRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        bookingService.addReview(1L, 5, "Excelente trabajo");

        verify(providerProfileRepository).refreshRatingStats(100L);
        verify(notificationService).notify(any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("Disputas en custodia: cliente abre disputa en estado CONCLUIDO, pasa a EN_DISPUTA y genera ticket DISPUTA_CONTRATACION")
    void openDispute_shouldTransitionToEnDisputaAndCreateSupportTicket() {
        authenticateAs(clientUser);
        Booking booking = Booking.builder()
                .id(1L)
                .folio("NJ-12345678")
                .client(clientUser)
                .provider(providerProfile)
                .service(fixedPriceService)
                .agreedPrice(BigDecimal.valueOf(650))
                .paymentMethod(PaymentMethod.TARJETA)
                .status(BookingStatus.CONCLUIDO)
                .build();

        when(bookingRepository.findByIdAndClient_Id(1L, 10L)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));
        when(bookingMapper.toDetail(any(), anyList(), anyList(), any(), any()))
                .thenReturn(BookingDetailResponse.builder().id(1L).status("EN_DISPUTA").disputeReason("La fuga sigue goteando").build());

        BookingDetailResponse res = bookingService.openDispute(1L, "La fuga sigue goteando", null);

        assertThat(res.getStatus()).isEqualTo("EN_DISPUTA");
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.EN_DISPUTA);
        assertThat(booking.getDisputeReason()).isEqualTo("La fuga sigue goteando");
        assertThat(booking.getDisputedAt()).isNotNull();

        ArgumentCaptor<SupportTicket> ticketCaptor = ArgumentCaptor.forClass(SupportTicket.class);
        verify(supportTicketRepository).save(ticketCaptor.capture());
        assertThat(ticketCaptor.getValue().getCategory()).isEqualTo(TicketCategory.DISPUTA_CONTRATACION);
        assertThat(ticketCaptor.getValue().getBooking()).isEqualTo(booking);
    }

    @Test
    @DisplayName("Disputas en custodia: Admin resuelve con ACUERDO_PARCIAL, ajusta agreedPrice, libera pago y cierra ticket asociado")
    void adminResolveDispute_shouldApplyPartialAgreementReleasePaymentAndCloseTicket() {
        authenticateAs(adminUser);
        Booking booking = Booking.builder()
                .id(1L)
                .folio("NJ-12345678")
                .client(clientUser)
                .provider(providerProfile)
                .service(fixedPriceService)
                .agreedPrice(BigDecimal.valueOf(800))
                .paymentMethod(PaymentMethod.TARJETA)
                .status(BookingStatus.EN_DISPUTA)
                .disputeReason("Quedo un detalle pendiente en el acabado")
                .build();

        SupportTicket openTicket = SupportTicket.builder()
                .id(50L)
                .booking(booking)
                .status(TicketStatus.ABIERTO)
                .build();

        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));
        when(supportTicketRepository.findByBooking_Id(1L)).thenReturn(List.of(openTicket));
        when(bookingMapper.toDetail(any(), anyList(), anyList(), any(), any()))
                .thenReturn(BookingDetailResponse.builder()
                        .id(1L)
                        .status("APROBADO")
                        .agreedPrice(BigDecimal.valueOf(500))
                        .disputeResolutionNote("Se acuerda ajuste a $500 MXN por acabado parcial")
                        .build());

        DisputeResolutionRequest req = new DisputeResolutionRequest(
                DisputeResolutionOutcome.ACUERDO_PARCIAL,
                "Se acuerda ajuste a $500 MXN por acabado parcial",
                BigDecimal.valueOf(500)
        );

        BookingDetailResponse res = bookingService.adminResolveDispute(1L, req);

        assertThat(res.getStatus()).isEqualTo("APROBADO");
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.APROBADO);
        assertThat(booking.getAgreedPrice()).isEqualByComparingTo("500");
        assertThat(booking.getDisputeResolutionNote()).isEqualTo("Se acuerda ajuste a $500 MXN por acabado parcial");
        assertThat(openTicket.getStatus()).isEqualTo(TicketStatus.RESUELTO);

        ArgumentCaptor<Payment> paymentCaptor = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).save(paymentCaptor.capture());
        assertThat(paymentCaptor.getValue().getStatus()).isEqualTo(PaymentStatus.LIBERADO);
        assertThat(paymentCaptor.getValue().getAmount()).isEqualByComparingTo("500");
    }

    @Test
    @DisplayName("Agenda inteligente por rango: rechaza solicitud si se traslapa con una visita existente de 3 horas")
    void create_shouldRejectOverlappingBookingRange() {
        authenticateAs(clientUser);
        fixedPriceService.setEstimatedDurationValue(120);
        fixedPriceService.setEstimatedDurationUnit(DurationUnit.MINUTOS);
        when(serviceOfferingRepository.findByIdAndIsActiveTrue(500L)).thenReturn(Optional.of(fixedPriceService));

        LocalDateTime baseDay = LocalDateTime.now().plusDays(3).withHour(10).withMinute(0).withSecond(0).withNano(0);
        Booking existingThreeHourBooking = Booking.builder()
                .id(77L)
                .folio("NJ-77777777")
                .provider(providerProfile)
                .service(fixedPriceService)
                .scheduledAt(baseDay)
                .scheduledEndAt(baseDay.plusHours(3)) // 10:00 a 13:00
                .status(BookingStatus.ACEPTADO)
                .build();

        LocalDateTime requestedAt1130 = baseDay.plusMinutes(90); // 11:30 (se traslapa con 10:00-13:00)
        when(bookingRepository.existsByProvider_IdAndScheduledAtAndStatusNotIn(100L, requestedAt1130, BookingStatus.SLOT_RELEASED))
                .thenReturn(false);
        when(bookingRepository.findByProvider_IdAndScheduledAtBetweenAndStatusNotInOrderByScheduledAtAsc(
                any(), any(), any(), any()))
                .thenReturn(List.of(existingThreeHourBooking));

        BookingRequest request = new BookingRequest();
        request.setServiceId(500L);
        request.setAddressLine("Av. Insurgentes 500");
        request.setCity("CDMX");
        request.setScheduledAt(requestedAt1130);
        request.setPaymentMethod(PaymentMethod.EFECTIVO);
        request.setUrgency(BookingUrgency.PROGRAMADO);

        assertThatThrownBy(() -> bookingService.create(request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("se traslapa con otro servicio del prestador");
    }

    @Test
    @DisplayName("Bloqueo de dias libres: prestador bloquea rango en su calendario e impide contrataciones en ese rango")
    void createProviderTimeOff_and_rejectClientBookingDuringTimeOff() {
        authenticateAs(providerUser);
        when(providerProfileRepository.findByUser_Id(20L)).thenReturn(Optional.of(providerProfile));
        when(bookingRepository.findByProvider_IdAndScheduledAtBetweenAndStatusNotInOrderByScheduledAtAsc(
                any(), any(), any(), any()))
                .thenReturn(List.of());
        when(providerTimeOffRepository.save(any(ProviderTimeOff.class))).thenAnswer(inv -> {
            ProviderTimeOff t = inv.getArgument(0);
            t.setId(9L);
            return t;
        });

        LocalDateTime vacationStart = LocalDateTime.now().plusDays(5).withHour(0).withMinute(0);
        LocalDateTime vacationEnd = vacationStart.plusDays(2);

        ProviderTimeOffResponse created = bookingService.createProviderTimeOff(
                new ProviderTimeOffRequest(vacationStart, vacationEnd, "Vacaciones familiares")
        );
        assertThat(created.id()).isEqualTo(9L);
        assertThat(created.reason()).isEqualTo("Vacaciones familiares");

        // Ahora el cliente intenta agendar dentro de esas vacaciones
        authenticateAs(clientUser);
        when(serviceOfferingRepository.findByIdAndIsActiveTrue(500L)).thenReturn(Optional.of(fixedPriceService));
        LocalDateTime requestedDuringVacation = vacationStart.plusHours(12);
        when(bookingRepository.existsByProvider_IdAndScheduledAtAndStatusNotIn(100L, requestedDuringVacation, BookingStatus.SLOT_RELEASED))
                .thenReturn(false);
        when(providerTimeOffRepository.existsByProvider_IdAndStartAtLessThanAndEndAtGreaterThan(
                any(), any(), any()))
                .thenReturn(true);

        BookingRequest request = new BookingRequest();
        request.setServiceId(500L);
        request.setAddressLine("Calle 10");
        request.setCity("CDMX");
        request.setScheduledAt(requestedDuringVacation);
        request.setPaymentMethod(PaymentMethod.EFECTIVO);
        request.setUrgency(BookingUrgency.PROGRAMADO);

        assertThatThrownBy(() -> bookingService.create(request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("tiene bloqueado ese horario o dia libre");
    }

    @Test
    @DisplayName("Portafolio Antes/Despues: prestador sube evidencias etiquetadas con ANTES y DESPUES")
    void addEvidence_shouldPersistStageAndMapInDetail() {
        authenticateAs(providerUser);
        Booking inProgressBooking = Booking.builder()
                .id(88L)
                .folio("NJ-EVID-88")
                .client(clientUser)
                .provider(providerProfile)
                .service(fixedPriceService)
                .agreedPrice(new BigDecimal("450.00"))
                .status(BookingStatus.EN_PROCESO)
                .paymentMethod(PaymentMethod.EFECTIVO)
                .urgency(BookingUrgency.PROGRAMADO)
                .build();

        when(providerProfileRepository.findByUser_Id(20L)).thenReturn(Optional.of(providerProfile));
        when(bookingRepository.findByIdAndProvider_Id(88L, 100L)).thenReturn(Optional.of(inProgressBooking));
        when(fileStorageService.store(any(), any())).thenReturn("/uploads/evidences/antes-1.jpg");
        when(evidenceRepository.save(any(BookingEvidence.class))).thenAnswer(inv -> {
            BookingEvidence ev = inv.getArgument(0);
            ev.setId(55L);
            return ev;
        });
        BookingEvidence savedEvidence = BookingEvidence.builder()
                .id(55L)
                .booking(inProgressBooking)
                .url("/uploads/evidences/antes-1.jpg")
                .description("Estado inicial del tablero")
                .stage(EvidenceStage.ANTES)
                .build();
        when(evidenceRepository.findByBooking_IdOrderByCreatedAtAsc(88L)).thenReturn(List.of(savedEvidence));

        bookingService.addEvidence(88L, null, "Estado inicial del tablero", EvidenceStage.ANTES);

        ArgumentCaptor<BookingEvidence> captor = ArgumentCaptor.forClass(BookingEvidence.class);
        verify(evidenceRepository).save(captor.capture());
        assertThat(captor.getValue().getStage()).isEqualTo(EvidenceStage.ANTES);

        BookingDetailResponse mappedDetail = new BookingMapper(reviewMapper)
                .toDetail(inProgressBooking, List.of(savedEvidence), List.of(), null, null);
        assertThat(mappedDetail.getEvidences()).hasSize(1);
        assertThat(mappedDetail.getEvidences().get(0).stage()).isEqualTo("ANTES");
    }

    @Test
    @DisplayName("Fase 1 Monedero y Comisiones: al liberar pago calcula comision (12%) y ganancia neta del prestador (88%)")
    void approveAndReleasePayment_and_providerDashboard_shouldCalculateCommissionSplit() {
        authenticateAs(clientUser);
        Booking concludedBooking = Booking.builder()
                .id(300L)
                .folio("NJ-FIN-300")
                .client(clientUser)
                .provider(providerProfile)
                .service(fixedPriceService)
                .agreedPrice(new BigDecimal("1000.00"))
                .status(BookingStatus.CONCLUIDO)
                .paymentMethod(PaymentMethod.EFECTIVO)
                .urgency(BookingUrgency.PROGRAMADO)
                .build();

        when(bookingRepository.findByIdAndClient_Id(300L, 10L)).thenReturn(Optional.of(concludedBooking));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        bookingService.approveAndReleasePayment(300L, null, null);

        ArgumentCaptor<Payment> paymentCaptor = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).save(paymentCaptor.capture());
        Payment savedPayment = paymentCaptor.getValue();

        assertThat(savedPayment.getAmount()).isEqualByComparingTo("1000.00");
        assertThat(savedPayment.getCommissionAmount()).isEqualByComparingTo("120.00");
        assertThat(savedPayment.getProviderNetAmount()).isEqualByComparingTo("880.00");
        assertThat(savedPayment.getPayoutReference()).startsWith("SPEI-");
    }

    @Test
    @DisplayName("Visita previa bidireccional: el prestador puede proponer visita de diagnostico con rango estimado y tarifa deducible")
    void requestOnsiteVisit_shouldUpdateScheduleFeeAndEstimatedRange() {
        authenticateAs(providerUser);
        Booking quoteBooking = Booking.builder()
                .id(401L)
                .folio("NJ-VIS-401")
                .client(clientUser)
                .provider(providerProfile)
                .service(quotePriceService)
                .agreedPrice(BigDecimal.ZERO)
                .status(BookingStatus.SOLICITADO)
                .paymentMethod(PaymentMethod.EFECTIVO)
                .urgency(BookingUrgency.PRONTO)
                .build();

        when(providerProfileRepository.findByUser_Id(20L)).thenReturn(Optional.of(providerProfile));
        when(bookingRepository.findByIdAndProvider_Id(401L, 100L)).thenReturn(Optional.of(quoteBooking));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        LocalDateTime proposedVisitAt = LocalDateTime.now().plusDays(2).withHour(11).withMinute(0).withSecond(0).withNano(0);
        OnsiteVisitProposalRequest req = new OnsiteVisitProposalRequest();
        req.setProposedScheduledAt(proposedVisitAt);
        req.setDiagnosticVisitFee(new BigDecimal("200.00"));
        req.setDiagnosticFeeDeductible(true);
        req.setEstimatedMinPrice(new BigDecimal("1200.00"));
        req.setEstimatedMaxPrice(new BigDecimal("1800.00"));
        req.setNotes("Necesito revisar el centro de carga y la distancia de la tuberia antes de cotizar.");

        bookingService.requestOnsiteVisit(401L, req);

        assertThat(quoteBooking.getRequiresOnsiteVisit()).isTrue();
        assertThat(quoteBooking.getOnsiteVisitProposedBy()).isEqualTo("PROVIDER");
        assertThat(quoteBooking.getScheduledAt()).isEqualTo(proposedVisitAt);
        assertThat(quoteBooking.getDiagnosticVisitFee()).isEqualByComparingTo("200.00");
        assertThat(quoteBooking.getDiagnosticFeeDeductible()).isTrue();
        assertThat(quoteBooking.getEstimatedMinPrice()).isEqualByComparingTo("1200.00");
        assertThat(quoteBooking.getEstimatedMaxPrice()).isEqualByComparingTo("1800.00");
        assertThat(quoteBooking.getOnsiteVisitNotes()).contains("centro de carga");
    }

    @Test
    @DisplayName("Cotizacion inteligente: excluye del total materiales que compra el cliente (MATERIAL_CLIENTE_APORTA) y descuenta visita previa deducible")
    void submitQuote_shouldExcludeClientProvidedMaterialsAndDeductDiagnosticFee() {
        authenticateAs(providerUser);
        Booking quoteBooking = Booking.builder()
                .id(402L)
                .folio("NJ-QUO-402")
                .client(clientUser)
                .provider(providerProfile)
                .service(quotePriceService)
                .agreedPrice(BigDecimal.ZERO)
                .requiresOnsiteVisit(true)
                .diagnosticVisitFee(new BigDecimal("200.00"))
                .diagnosticFeeDeductible(true)
                .status(BookingStatus.SOLICITADO)
                .paymentMethod(PaymentMethod.TARJETA)
                .urgency(BookingUrgency.PROGRAMADO)
                .build();

        when(providerProfileRepository.findByUser_Id(20L)).thenReturn(Optional.of(providerProfile));
        when(bookingRepository.findByIdAndProvider_Id(402L, 100L)).thenReturn(Optional.of(quoteBooking));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        BookingQuoteItemRequest laborItem = new BookingQuoteItemRequest();
        laborItem.setConcept("Mano de obra instalacion centro de carga");
        laborItem.setQuantity(BigDecimal.ONE);
        laborItem.setUnit("servicio");
        laborItem.setUnitCost(new BigDecimal("850.00"));
        laborItem.setItemType(QuoteItemType.MANO_DE_OBRA);

        BookingQuoteItemRequest toolItem = new BookingQuoteItemRequest();
        toolItem.setConcept("Renta / uso de rotomartillo industrial");
        toolItem.setQuantity(BigDecimal.ONE);
        toolItem.setUnit("servicio");
        toolItem.setUnitCost(new BigDecimal("150.00"));
        toolItem.setItemType(QuoteItemType.HERRAMIENTA);

        // Material listado para que lo compre el cliente ($640 referenciales, no se suma al cobro del prestador)
        BookingQuoteItemRequest clientMaterial = new BookingQuoteItemRequest();
        clientMaterial.setConcept("20m Cable THW Cal. 10 + Pastilla 20A (Compra por cuenta del cliente)");
        clientMaterial.setQuantity(BigDecimal.ONE);
        clientMaterial.setUnit("lote");
        clientMaterial.setUnitCost(new BigDecimal("640.00"));
        clientMaterial.setItemType(QuoteItemType.MATERIAL_CLIENTE_APORTA);

        BookingQuoteRequest quoteRequest = new BookingQuoteRequest();
        quoteRequest.setItems(List.of(laborItem, toolItem, clientMaterial));
        quoteRequest.setApplyDiagnosticFeeDiscount(true);
        quoteRequest.setNote("Incluye descuento de $200 por la visita de diagnostico.");

        bookingService.submitQuote(402L, quoteRequest);

        // Subtotal cobrado por el prestador = 850 + 150 = 1000; menos $200 visita deducible = $800.00
        assertThat(quoteBooking.getStatus()).isEqualTo(BookingStatus.COTIZADO);
        assertThat(quoteBooking.getQuoteTotal()).isEqualByComparingTo("800.00");
        assertThat(quoteBooking.getQuoteItems()).hasSize(3);
        verify(notificationService).notify(
                eq(clientUser),
                eq(quoteBooking),
                eq("BOOKING_COTIZADO"),
                eq("Recibiste una cotizacion"),
                contains("800.00"),
                eq("/mis-contrataciones/402")
        );
    }

    @Test
    @DisplayName("Notificaciones paso a paso: aceptar cotizacion notifica al prestador y confirmar visita notifica al cliente")
    void acceptQuoteAndConfirmVisit_shouldNotifyProviderAndClient() {
        Booking quotedBooking = Booking.builder()
                .id(403L)
                .folio("NJ-QUO-403")
                .client(clientUser)
                .provider(providerProfile)
                .service(quotePriceService)
                .quoteTotal(new BigDecimal("1250.00"))
                .status(BookingStatus.COTIZADO)
                .paymentMethod(PaymentMethod.TARJETA)
                .urgency(BookingUrgency.PROGRAMADO)
                .build();

        authenticateAs(clientUser);
        when(bookingRepository.findByIdAndClient_Id(403L, 10L)).thenReturn(Optional.of(quotedBooking));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        com.nexjob.platform.dto.request.AcceptQuoteRequest acceptReq = new com.nexjob.platform.dto.request.AcceptQuoteRequest();
        acceptReq.setDeliveryMethod(com.nexjob.platform.enums.DeliveryMethod.DOMICILIO);
        acceptReq.setAddressLine("Calle Insurgentes 500");
        acceptReq.setCity("CDMX");

        bookingService.acceptQuote(403L, acceptReq);

        assertThat(quotedBooking.getStatus()).isEqualTo(BookingStatus.COTIZACION_ACEPTADA);
        verify(notificationService).notify(
                eq(providerUser),
                eq(quotedBooking),
                eq("BOOKING_QUOTE_ACCEPTED"),
                eq("El cliente acepto tu cotizacion"),
                contains("1250.00"),
                eq("/prestador/contrataciones/403")
        );

        // Ahora el prestador confirma la visita (COTIZACION_ACEPTADA -> ACEPTADO)
        authenticateAs(providerUser);
        when(providerProfileRepository.findByUser_Id(20L)).thenReturn(Optional.of(providerProfile));
        when(bookingRepository.findByIdAndProvider_Id(403L, 100L)).thenReturn(Optional.of(quotedBooking));

        bookingService.updateStatus(403L, BookingStatus.ACEPTADO, "Visita agendada");

        assertThat(quotedBooking.getStatus()).isEqualTo(BookingStatus.ACEPTADO);
        verify(notificationService).notify(
                eq(clientUser),
                eq(quotedBooking),
                eq("BOOKING_ACEPTADO"),
                eq("¡Visita confirmada por el prestador!"),
                contains("confirmo la visita de tu cotizacion aceptada"),
                eq("/mis-contrataciones/403")
        );
    }

    @Test
    @DisplayName("Notificaciones de chat: un mensaje nuevo notifica tanto al prestador como al cliente segun quien lo envie")
    void sendMessage_shouldNotifyCounterpartForBothClientAndProvider() {
        Booking activeBooking = Booking.builder()
                .id(404L)
                .folio("NJ-MSG-404")
                .client(clientUser)
                .provider(providerProfile)
                .service(fixedPriceService)
                .status(BookingStatus.ACEPTADO)
                .build();

        when(bookingRepository.findById(404L)).thenReturn(Optional.of(activeBooking));
        when(messageRepository.save(any(BookingMessage.class))).thenAnswer(inv -> {
            BookingMessage m = inv.getArgument(0);
            m.setId(900L);
            return m;
        });
        when(bookingMapper.toMessageResponse(any())).thenReturn(
                new BookingMessageResponse(900L, 404L, 10L, "Juan", "CLIENT", "Hola", false, LocalDateTime.now())
        );

        // 1. Cliente envia mensaje -> Notifica al Prestador
        authenticateAs(clientUser);
        bookingService.sendMessage(404L, new BookingMessageRequest("Hola maestro, ¿a que hora llega?"));

        verify(notificationService).notify(
                eq(providerUser),
                eq(activeBooking),
                eq("BOOKING_MESSAGE"),
                eq("Nuevo mensaje del cliente (NJ-MSG-404)"),
                contains("Juan: Hola maestro"),
                eq("/prestador/contrataciones/404")
        );

        // 2. Prestador envia mensaje -> Notifica al Cliente
        authenticateAs(providerUser);
        bookingService.sendMessage(404L, new BookingMessageRequest("Buen dia Juan, llego a las 10:00 AM puntual."));

        verify(notificationService).notify(
                eq(clientUser),
                eq(activeBooking),
                eq("BOOKING_MESSAGE"),
                eq("Nuevo mensaje de Plomeria Gomez"),
                contains("Buen dia Juan"),
                eq("/mis-contrataciones/404")
        );
    }

    @Test
    @DisplayName("Cotizacion: impide enviar cantidades o costos unitarios negativos")
    void submitQuote_shouldRejectNegativeValues() {
        authenticateAs(providerUser);
        Booking quoteBooking = Booking.builder()
                .id(405L)
                .folio("NJ-QUO-405")
                .client(clientUser)
                .provider(providerProfile)
                .service(quotePriceService)
                .status(BookingStatus.SOLICITADO)
                .build();

        when(providerProfileRepository.findByUser_Id(20L)).thenReturn(Optional.of(providerProfile));
        when(bookingRepository.findByIdAndProvider_Id(405L, 100L)).thenReturn(Optional.of(quoteBooking));

        BookingQuoteItemRequest negativeCostItem = new BookingQuoteItemRequest();
        negativeCostItem.setConcept("Cable calibre 12");
        negativeCostItem.setQuantity(BigDecimal.ONE);
        negativeCostItem.setUnit("metro");
        negativeCostItem.setUnitCost(new BigDecimal("-150.00"));

        BookingQuoteRequest req = new BookingQuoteRequest();
        req.setItems(List.of(negativeCostItem));

        assertThatThrownBy(() -> bookingService.submitQuote(405L, req))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("El costo unitario no puede ser negativo");
    }

    @Test
    @DisplayName("Cotizacion: acepta cantidad 1 y fracciones >= 1, y rechaza cantidades menores a 1 o negativas")
    void submitQuote_shouldEnforceMinimumQuantityOfOneAndNoNegatives() {
        authenticateAs(providerUser);
        Booking quoteBooking = Booking.builder()
                .id(406L)
                .folio("NJ-QUO-406")
                .client(clientUser)
                .provider(providerProfile)
                .service(quotePriceService)
                .status(BookingStatus.SOLICITADO)
                .build();

        when(providerProfileRepository.findByUser_Id(20L)).thenReturn(Optional.of(providerProfile));
        when(bookingRepository.findByIdAndProvider_Id(406L, 100L)).thenReturn(Optional.of(quoteBooking));

        // Cantidad 0.5 -> rechazada (minimo 1)
        BookingQuoteItemRequest subOneItem = new BookingQuoteItemRequest();
        subOneItem.setConcept("Cable THW");
        subOneItem.setQuantity(new BigDecimal("0.5"));
        subOneItem.setUnit("metro");
        subOneItem.setUnitCost(new BigDecimal("25.00"));
        subOneItem.setItemType(QuoteItemType.MATERIAL);

        BookingQuoteRequest reqSubOne = new BookingQuoteRequest();
        reqSubOne.setItems(List.of(subOneItem));
        assertThatThrownBy(() -> bookingService.submitQuote(406L, reqSubOne))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("cantidad minima");

        // Cantidad negativa -> rechazada
        BookingQuoteItemRequest negativeQtyItem = new BookingQuoteItemRequest();
        negativeQtyItem.setConcept("Cable THW");
        negativeQtyItem.setQuantity(new BigDecimal("-2"));
        negativeQtyItem.setUnit("metro");
        negativeQtyItem.setUnitCost(new BigDecimal("25.00"));
        negativeQtyItem.setItemType(QuoteItemType.MATERIAL);

        BookingQuoteRequest reqNegative = new BookingQuoteRequest();
        reqNegative.setItems(List.of(negativeQtyItem));
        assertThatThrownBy(() -> bookingService.submitQuote(406L, reqNegative))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("no puede ser negativa");

        // Cantidad 1 y 1.5 + material del cliente con costo null (referencial) -> aceptados
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));
        BookingQuoteItemRequest qtyOneItem = new BookingQuoteItemRequest();
        qtyOneItem.setConcept("Mano de obra");
        qtyOneItem.setQuantity(BigDecimal.ONE);
        qtyOneItem.setUnit("servicio");
        qtyOneItem.setUnitCost(new BigDecimal("500.00"));
        qtyOneItem.setItemType(QuoteItemType.MANO_DE_OBRA);

        BookingQuoteItemRequest qtyFracItem = new BookingQuoteItemRequest();
        qtyFracItem.setConcept("Tubo CPVC");
        qtyFracItem.setQuantity(new BigDecimal("1.5"));
        qtyFracItem.setUnit("metro");
        qtyFracItem.setUnitCost(new BigDecimal("100.00"));
        qtyFracItem.setItemType(QuoteItemType.MATERIAL);

        BookingQuoteItemRequest clientMatNoPrice = new BookingQuoteItemRequest();
        clientMatNoPrice.setConcept("Llave mezcladora");
        clientMatNoPrice.setQuantity(BigDecimal.ONE);
        clientMatNoPrice.setUnit("pieza");
        clientMatNoPrice.setUnitCost(null);
        clientMatNoPrice.setItemType(QuoteItemType.MATERIAL_CLIENTE_APORTA);

        BookingQuoteRequest validReq = new BookingQuoteRequest();
        validReq.setItems(List.of(qtyOneItem, qtyFracItem, clientMatNoPrice));

        bookingService.submitQuote(406L, validReq);

        assertThat(quoteBooking.getQuoteTotal()).isEqualByComparingTo("650.00");
        assertThat(quoteBooking.getQuoteItems().get(2).getUnitCost()).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("Cotizacion: rechaza precio unitario $0 en conceptos cobrados, mas de 2 decimales y montos fuera de limite")
    void submitQuote_shouldRejectInvalidUnitCosts() {
        authenticateAs(providerUser);
        Booking quoteBooking = Booking.builder()
                .id(407L)
                .folio("NJ-QUO-407")
                .client(clientUser)
                .provider(providerProfile)
                .service(quotePriceService)
                .status(BookingStatus.SOLICITADO)
                .build();

        when(providerProfileRepository.findByUser_Id(20L)).thenReturn(Optional.of(providerProfile));
        when(bookingRepository.findByIdAndProvider_Id(407L, 100L)).thenReturn(Optional.of(quoteBooking));

        // Precio $0 en material cobrado -> rechazado
        BookingQuoteItemRequest zeroCostItem = new BookingQuoteItemRequest();
        zeroCostItem.setConcept("Pastilla termomagnetica");
        zeroCostItem.setQuantity(BigDecimal.ONE);
        zeroCostItem.setUnit("pieza");
        zeroCostItem.setUnitCost(BigDecimal.ZERO);
        zeroCostItem.setItemType(QuoteItemType.MATERIAL);

        BookingQuoteRequest zeroReq = new BookingQuoteRequest();
        zeroReq.setItems(List.of(zeroCostItem));
        assertThatThrownBy(() -> bookingService.submitQuote(407L, zeroReq))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("debe ser mayor a $0.00 MXN");

        // Mas de 2 decimales -> rechazado
        BookingQuoteItemRequest threeDecimalsItem = new BookingQuoteItemRequest();
        threeDecimalsItem.setConcept("Pastilla termomagnetica");
        threeDecimalsItem.setQuantity(BigDecimal.ONE);
        threeDecimalsItem.setUnit("pieza");
        threeDecimalsItem.setUnitCost(new BigDecimal("125.555"));
        threeDecimalsItem.setItemType(QuoteItemType.MATERIAL);

        BookingQuoteRequest decReq = new BookingQuoteRequest();
        decReq.setItems(List.of(threeDecimalsItem));
        assertThatThrownBy(() -> bookingService.submitQuote(407L, decReq))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("hasta 2 decimales");

        // Excede el maximo permitido -> rechazado
        BookingQuoteItemRequest overflowItem = new BookingQuoteItemRequest();
        overflowItem.setConcept("Obra mayor");
        overflowItem.setQuantity(BigDecimal.ONE);
        overflowItem.setUnit("servicio");
        overflowItem.setUnitCost(new BigDecimal("10000000.00"));
        overflowItem.setItemType(QuoteItemType.MANO_DE_OBRA);

        BookingQuoteRequest maxReq = new BookingQuoteRequest();
        maxReq.setItems(List.of(overflowItem));
        assertThatThrownBy(() -> bookingService.submitQuote(407L, maxReq))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("excede el limite permitido");
    }

    @Test
    @DisplayName("Bean Validation: valida DTOs de cotizacion (cantidad minima 1, sin negativos, precios > 0 para conceptos cobrados)")
    void beanValidation_quoteRequestDtos_shouldEnforceQuantityAndPriceConstraints() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();

            // 1) BookingQuoteItemRequest valido con cantidad = 1
            BookingQuoteItemRequest validItem = new BookingQuoteItemRequest();
            validItem.setConcept("Mano de obra");
            validItem.setQuantity(BigDecimal.ONE);
            validItem.setUnit("servicio");
            validItem.setUnitCost(new BigDecimal("450.00"));
            validItem.setItemType(QuoteItemType.MANO_DE_OBRA);
            assertThat(validator.validate(validItem)).isEmpty();

            // 2) BookingQuoteItemRequest con cantidad = 0.5 -> invalido
            BookingQuoteItemRequest lowQty = new BookingQuoteItemRequest();
            lowQty.setConcept("Cable");
            lowQty.setQuantity(new BigDecimal("0.5"));
            lowQty.setUnit("metro");
            lowQty.setUnitCost(new BigDecimal("25.00"));
            lowQty.setItemType(QuoteItemType.MATERIAL);
            assertThat(validator.validate(lowQty)).isNotEmpty();

            // 3) BookingQuoteItemRequest cobrado con precio 0 -> invalido
            BookingQuoteItemRequest zeroBillable = new BookingQuoteItemRequest();
            zeroBillable.setConcept("Cable");
            zeroBillable.setQuantity(BigDecimal.ONE);
            zeroBillable.setUnit("metro");
            zeroBillable.setUnitCost(BigDecimal.ZERO);
            zeroBillable.setItemType(QuoteItemType.MATERIAL);
            assertThat(validator.validate(zeroBillable)).isNotEmpty();

            // 4) MATERIAL_CLIENTE_APORTA con precio 0 -> valido
            BookingQuoteItemRequest clientMat = new BookingQuoteItemRequest();
            clientMat.setConcept("Pintura vinilica");
            clientMat.setQuantity(BigDecimal.ONE);
            clientMat.setUnit("cubeta");
            clientMat.setUnitCost(BigDecimal.ZERO);
            clientMat.setItemType(QuoteItemType.MATERIAL_CLIENTE_APORTA);
            assertThat(validator.validate(clientMat)).isEmpty();

            // 5) ProviderQuoteCatalogItemRequest con cantidad < 1 o precio 0 -> invalido
            ProviderQuoteCatalogItemRequest badCatalog = new ProviderQuoteCatalogItemRequest();
            badCatalog.setConcept("Contacto duplex");
            badCatalog.setDefaultQuantity(new BigDecimal("0.5"));
            badCatalog.setUnit("pieza");
            badCatalog.setUnitCost(BigDecimal.ZERO);
            assertThat(validator.validate(badCatalog)).hasSizeGreaterThanOrEqualTo(2);

            // 6) QuoteSubmitRequest con precio negativo -> invalido
            QuoteSubmitRequest badDirectQuote = new QuoteSubmitRequest();
            badDirectQuote.setServiceOfferingId(1L);
            badDirectQuote.setPrice(new BigDecimal("-50.00"));
            badDirectQuote.setAvailableAt(LocalDateTime.now().plusDays(1));
            assertThat(validator.validate(badDirectQuote)).isNotEmpty();
        }
    }

    @Test
    @DisplayName("Validacion de horario: impide pasar de ACEPTADO a EN_PROCESO antes de la fecha/hora programada")
    void updateStatus_shouldBlockEnProcesoBeforeScheduledAt() {
        authenticateAs(providerUser);
        when(providerProfileRepository.findByUser_Id(20L)).thenReturn(Optional.of(providerProfile));

        Booking futureBooking = Booking.builder()
                .id(501L)
                .folio("NJ-FUT-501")
                .client(clientUser)
                .provider(providerProfile)
                .service(fixedPriceService)
                .scheduledAt(LocalDateTime.now().plusDays(2).withHour(14).withMinute(0))
                .status(BookingStatus.ACEPTADO)
                .build();
        when(bookingRepository.findByIdAndProvider_Id(501L, 100L)).thenReturn(Optional.of(futureBooking));

        assertThatThrownBy(() -> bookingService.updateStatus(501L, BookingStatus.EN_PROCESO, "Iniciando antes"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("No puedes iniciar el servicio antes de la fecha y hora programada");

        verify(bookingRepository, never()).save(any());
    }

    @Test
    @DisplayName("Validacion de horario: impide pasar a EN_PROCESO mientras exista una solicitud de reprogramacion PENDIENTE")
    void updateStatus_shouldBlockEnProcesoWhenRescheduleIsPending() {
        authenticateAs(providerUser);
        when(providerProfileRepository.findByUser_Id(20L)).thenReturn(Optional.of(providerProfile));

        Booking pendingRescheduleBooking = Booking.builder()
                .id(502L)
                .folio("NJ-RES-502")
                .client(clientUser)
                .provider(providerProfile)
                .service(fixedPriceService)
                .scheduledAt(LocalDateTime.now().minusMinutes(5))
                .proposedScheduledAt(LocalDateTime.now().plusHours(2))
                .rescheduleStatus(RescheduleStatus.PENDIENTE)
                .status(BookingStatus.ACEPTADO)
                .build();
        when(bookingRepository.findByIdAndProvider_Id(502L, 100L)).thenReturn(Optional.of(pendingRescheduleBooking));

        assertThatThrownBy(() -> bookingService.updateStatus(502L, BookingStatus.EN_PROCESO, "Iniciando"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Hay un cambio de fecha/horario pendiente de respuesta del cliente");

        verify(bookingRepository, never()).save(any());
    }

    @Test
    @DisplayName("Validacion de horario: permite pasar de ACEPTADO a EN_PROCESO cuando la hora programada ya llego")
    void updateStatus_shouldAllowEnProcesoWhenScheduledTimeArrived() {
        authenticateAs(providerUser);
        when(providerProfileRepository.findByUser_Id(20L)).thenReturn(Optional.of(providerProfile));

        Booking readyBooking = Booking.builder()
                .id(503L)
                .folio("NJ-RDY-503")
                .client(clientUser)
                .provider(providerProfile)
                .service(fixedPriceService)
                .scheduledAt(LocalDateTime.now().minusMinutes(5))
                .rescheduleStatus(RescheduleStatus.NINGUNO)
                .status(BookingStatus.ACEPTADO)
                .build();
        when(bookingRepository.findByIdAndProvider_Id(503L, 100L)).thenReturn(Optional.of(readyBooking));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));
        when(bookingMapper.toDetail(any(), anyList(), anyList(), any(), any()))
                .thenReturn(BookingDetailResponse.builder().id(503L).status("EN_PROCESO").build());

        BookingDetailResponse res = bookingService.updateStatus(503L, BookingStatus.EN_PROCESO, "Iniciando en horario");

        assertThat(res.getStatus()).isEqualTo("EN_PROCESO");
        assertThat(readyBooking.getStatus()).isEqualTo(BookingStatus.EN_PROCESO);
    }

    @Test
    @DisplayName("Reprogramacion: prestador solicita adelantar horario, valida agenda y deja rescheduleStatus en PENDIENTE")
    void requestReschedule_shouldSaveProposalAndNotifyClient() {
        authenticateAs(providerUser);
        when(providerProfileRepository.findByUser_Id(20L)).thenReturn(Optional.of(providerProfile));

        LocalDateTime originalSchedule = LocalDateTime.now().plusDays(3).withHour(16).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime proposedEarlier = LocalDateTime.now().plusHours(1).withSecond(0).withNano(0);

        Booking booking = Booking.builder()
                .id(504L)
                .folio("NJ-RES-504")
                .client(clientUser)
                .provider(providerProfile)
                .service(fixedPriceService)
                .scheduledAt(originalSchedule)
                .rescheduleStatus(RescheduleStatus.NINGUNO)
                .status(BookingStatus.ACEPTADO)
                .build();

        when(bookingRepository.findByIdAndProvider_Id(504L, 100L)).thenReturn(Optional.of(booking));
        when(bookingRepository.findByProvider_IdAndScheduledAtBetweenAndStatusNotInOrderByScheduledAtAsc(
                any(), any(), any(), any())).thenReturn(List.of());
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        BookingRescheduleRequest req = new BookingRescheduleRequest(
                proposedEarlier,
                "Me desocupe antes de otro servicio cercano y puedo acudir hoy mismo"
        );

        bookingService.requestReschedule(504L, req);

        assertThat(booking.getRescheduleStatus()).isEqualTo(RescheduleStatus.PENDIENTE);
        assertThat(booking.getProposedScheduledAt()).isEqualTo(proposedEarlier);
        assertThat(booking.getScheduledAt()).isEqualTo(originalSchedule); // No cambia hasta que el cliente apruebe
        assertThat(booking.getRescheduleReason()).contains("Me desocupe antes");

        verify(notificationService).notify(
                eq(clientUser),
                eq(booking),
                eq("BOOKING_RESCHEDULE_REQUESTED"),
                eq("Solicitud de cambio de fecha/horario"),
                contains("propuso cambiar la fecha/horario"),
                eq("/mis-contrataciones/504")
        );
    }

    @Test
    @DisplayName("Reprogramacion: cuando el cliente APRUEBA el nuevo horario, se actualiza scheduledAt y el prestador ya puede iniciar en esa hora")
    void respondReschedule_shouldUpdateScheduledAtWhenApproved() {
        authenticateAs(clientUser);

        LocalDateTime originalFuture = LocalDateTime.now().plusDays(2).withHour(15).withMinute(0);
        LocalDateTime proposedNow = LocalDateTime.now().plusMinutes(5).withSecond(0).withNano(0);

        Booking booking = Booking.builder()
                .id(505L)
                .folio("NJ-RES-505")
                .client(clientUser)
                .provider(providerProfile)
                .service(fixedPriceService)
                .scheduledAt(originalFuture)
                .proposedScheduledAt(proposedNow)
                .proposedScheduledEndAt(proposedNow.plusMinutes(120))
                .rescheduleReason("Se me cancelo el servicio previo, puedo pasar ahora")
                .rescheduleStatus(RescheduleStatus.PENDIENTE)
                .status(BookingStatus.ACEPTADO)
                .build();

        when(bookingRepository.findByIdAndClient_Id(505L, 10L)).thenReturn(Optional.of(booking));
        when(bookingRepository.findByProvider_IdAndScheduledAtBetweenAndStatusNotInOrderByScheduledAtAsc(
                any(), any(), any(), any())).thenReturn(List.of());
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        bookingService.respondReschedule(505L, new RescheduleDecisionRequest(true, "Perfecto, aqui te espero"));

        assertThat(booking.getRescheduleStatus()).isEqualTo(RescheduleStatus.APROBADO);
        assertThat(booking.getScheduledAt()).isEqualTo(proposedNow);
        assertThat(booking.getRescheduleResponseNote()).isEqualTo("Perfecto, aqui te espero");

        // Como proposedNow esta a +5 minutos (dentro de la tolerancia de 15 min), el prestador ya puede iniciar
        authenticateAs(providerUser);
        when(providerProfileRepository.findByUser_Id(20L)).thenReturn(Optional.of(providerProfile));
        when(bookingRepository.findByIdAndProvider_Id(505L, 100L)).thenReturn(Optional.of(booking));

        bookingService.updateStatus(505L, BookingStatus.EN_PROCESO, "Iniciando en nuevo horario aprobado");
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.EN_PROCESO);
    }

    @Test
    @DisplayName("Reprogramacion: cuando el cliente RECHAZA el cambio, se mantiene la fecha/hora original y no puede iniciar antes")
    void respondReschedule_shouldKeepOriginalScheduleWhenRejected() {
        authenticateAs(clientUser);

        LocalDateTime originalFuture = LocalDateTime.now().plusDays(2).withHour(15).withMinute(0);
        LocalDateTime proposedNow = LocalDateTime.now().plusMinutes(5).withSecond(0).withNano(0);

        Booking booking = Booking.builder()
                .id(506L)
                .folio("NJ-RES-506")
                .client(clientUser)
                .provider(providerProfile)
                .service(fixedPriceService)
                .scheduledAt(originalFuture)
                .proposedScheduledAt(proposedNow)
                .proposedScheduledEndAt(proposedNow.plusMinutes(120))
                .rescheduleReason("Puedo acudir hoy")
                .rescheduleStatus(RescheduleStatus.PENDIENTE)
                .status(BookingStatus.ACEPTADO)
                .build();

        when(bookingRepository.findByIdAndClient_Id(506L, 10L)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        bookingService.respondReschedule(506L, new RescheduleDecisionRequest(false, "Hoy no estoy en casa"));

        assertThat(booking.getRescheduleStatus()).isEqualTo(RescheduleStatus.RECHAZADO);
        assertThat(booking.getScheduledAt()).isEqualTo(originalFuture);
        assertThat(booking.getRescheduleResponseNote()).isEqualTo("Hoy no estoy en casa");

        // Si el prestador intenta iniciar ahora, debe seguir bloqueado porque la fecha original es en 2 dias
        authenticateAs(providerUser);
        when(providerProfileRepository.findByUser_Id(20L)).thenReturn(Optional.of(providerProfile));
        when(bookingRepository.findByIdAndProvider_Id(506L, 100L)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> bookingService.updateStatus(506L, BookingStatus.EN_PROCESO, "Intentando iniciar"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("No puedes iniciar el servicio antes de la fecha y hora programada");
    }

    @Test
    @DisplayName("Cotizacion: el cliente puede solicitar ajuste (recotizacion) sin perder el folio y el prestador envia v2")
    void requestQuoteRevision_andResubmitQuote_shouldKeepFolioAndIncrementVersion() {
        authenticateAs(clientUser);

        Booking booking = Booking.builder()
                .id(601L)
                .folio("NJ-QREV-601")
                .client(clientUser)
                .provider(providerProfile)
                .service(quotePriceService)
                .quoteTotal(new BigDecimal("1800.00"))
                .quoteSentAt(LocalDateTime.now().minusHours(1))
                .quoteVersion(1)
                .status(BookingStatus.COTIZADO)
                .build();

        when(bookingRepository.findByIdAndClient_Id(601L, 10L)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        bookingService.requestQuoteRevision(601L, new QuoteRevisionRequest("Yo compro el material, cotizame solo mano de obra"));

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.SOLICITADO);
        assertThat(booking.getQuoteRevisionNote()).isEqualTo("Yo compro el material, cotizame solo mano de obra");

        // Ahora el prestador reenvia la cotizacion ajustada
        authenticateAs(providerUser);
        when(providerProfileRepository.findByUser_Id(20L)).thenReturn(Optional.of(providerProfile));
        when(bookingRepository.findByIdAndProvider_Id(601L, 100L)).thenReturn(Optional.of(booking));
        when(bookingRepository.findByProvider_IdAndScheduledAtBetweenAndStatusNotInOrderByScheduledAtAsc(
                any(), any(), any(), any())).thenReturn(List.of());

        BookingQuoteItemRequest laborItem = new BookingQuoteItemRequest();
        laborItem.setConcept("Mano de obra instalacion");
        laborItem.setQuantity(new BigDecimal("1"));
        laborItem.setUnit("servicio");
        laborItem.setUnitCost(new BigDecimal("950.00"));
        laborItem.setItemType(QuoteItemType.MANO_DE_OBRA);

        LocalDateTime proposedVisit = LocalDateTime.now().plusDays(1).withHour(11).withMinute(0).withSecond(0).withNano(0);
        BookingQuoteRequest quoteReq = new BookingQuoteRequest();
        quoteReq.setItems(List.of(laborItem));
        quoteReq.setNote("Actualizado solo mano de obra");
        quoteReq.setProposedScheduledAt(proposedVisit);

        bookingService.submitQuote(601L, quoteReq);

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.COTIZADO);
        assertThat(booking.getQuoteTotal()).isEqualByComparingTo("950.00");
        assertThat(booking.getQuoteVersion()).isEqualTo(2);
        assertThat(booking.getQuoteRevisionNote()).isNull();
        assertThat(booking.getScheduledAt()).isEqualTo(proposedVisit);
        assertThat(booking.getScheduledEndAt()).isNotNull();
    }

    @Test
    @DisplayName("Cotizacion: al aceptar cotizacion con estimatedDeliveryDate sin hora explicita, agenda a las 09:00 hrs en vez de 00:00")
    void acceptQuote_shouldScheduleAtWorkingHourInsteadOfMidnight() {
        authenticateAs(clientUser);

        LocalDate deliveryDate = LocalDate.now().plusDays(3);
        Booking booking = Booking.builder()
                .id(602L)
                .folio("NJ-QACC-602")
                .client(clientUser)
                .provider(providerProfile)
                .service(quotePriceService)
                .quoteTotal(new BigDecimal("1200.00"))
                .estimatedDeliveryDate(deliveryDate)
                .status(BookingStatus.COTIZADO)
                .build();

        when(bookingRepository.findByIdAndClient_Id(602L, 10L)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        AcceptQuoteRequest acceptReq = new AcceptQuoteRequest();
        acceptReq.setDeliveryMethod(DeliveryMethod.DOMICILIO);
        acceptReq.setAddressLine("Av. Reforma 100");
        acceptReq.setCity("CDMX");

        bookingService.acceptQuote(602L, acceptReq);

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.COTIZACION_ACEPTADA);
        assertThat(booking.getScheduledAt()).isEqualTo(deliveryDate.atTime(9, 0));
        assertThat(booking.getScheduledEndAt()).isNotNull();
    }

    @Test
    @DisplayName("Visita previa: cliente debe proporcionar direccion si falta y al aceptar pasa a CONFIRMADA y notifica al prestador")
    void respondOnsiteVisitByClient_acceptShouldRequireAddressAndConfirm() {
        authenticateAs(clientUser);

        LocalDateTime proposed = LocalDateTime.now().plusDays(2).withHour(10).withMinute(0).withSecond(0).withNano(0);
        Booking booking = Booking.builder()
                .id(701L)
                .folio("NJ-OV-701")
                .client(clientUser)
                .provider(providerProfile)
                .service(quotePriceService)
                .agreedPrice(BigDecimal.ZERO)
                .requiresOnsiteVisit(true)
                .onsiteVisitProposedBy("PROVIDER")
                .onsiteVisitStatus(OnsiteVisitStatus.PENDIENTE_CLIENTE)
                .onsiteVisitProposedAt(proposed)
                .scheduledAt(proposed)
                .status(BookingStatus.SOLICITADO)
                .paymentMethod(PaymentMethod.EFECTIVO)
                .urgency(BookingUrgency.PROGRAMADO)
                .build();

        when(bookingRepository.findByIdAndClient_Id(701L, 10L)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));
        when(bookingRepository.findByProvider_IdAndScheduledAtBetweenAndStatusNotInOrderByScheduledAtAsc(
                any(), any(), any(), any())).thenReturn(List.of());
        when(providerTimeOffRepository.existsByProvider_IdAndStartAtLessThanAndEndAtGreaterThan(
                any(), any(), any())).thenReturn(false);

        // Sin direccion ni ciudad debe rechazar
        assertThatThrownBy(() -> bookingService.respondOnsiteVisitByClient(
                701L, new OnsiteVisitDecisionRequest("ACCEPT", null, null, null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("direccion y ciudad");

        // Con direccion y ciudad confirma correctamente
        bookingService.respondOnsiteVisitByClient(
                701L, new OnsiteVisitDecisionRequest("ACCEPT", null, "Calle Madero 45", "Ciudad de Mexico", "Te espero en planta baja"));

        assertThat(booking.getOnsiteVisitStatus()).isEqualTo(OnsiteVisitStatus.CONFIRMADA);
        assertThat(booking.getAddressLine()).isEqualTo("Calle Madero 45");
        assertThat(booking.getCity()).isEqualTo("Ciudad de Mexico");
        assertThat(booking.getScheduledAt()).isEqualTo(proposed);
        verify(notificationService).notify(
                eq(providerUser), eq(booking), eq("BOOKING_ONSITE_VISIT_ACCEPTED"), anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("Visita previa: cliente solo puede modificar fecha/hora tras ponerse de acuerdo con el prestador en el chat")
    void respondOnsiteVisitByClient_proposeRescheduleShouldRequireMutualChatAgreement() {
        authenticateAs(clientUser);

        LocalDateTime initialSlot = LocalDateTime.now().plusDays(2).withHour(10).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime agreedSlot = LocalDateTime.now().plusDays(3).withHour(16).withMinute(30).withSecond(0).withNano(0);
        Booking booking = Booking.builder()
                .id(702L)
                .folio("NJ-OV-702")
                .client(clientUser)
                .provider(providerProfile)
                .service(quotePriceService)
                .agreedPrice(BigDecimal.ZERO)
                .addressLine("Av. Juarez 120")
                .city("Guadalajara")
                .requiresOnsiteVisit(true)
                .onsiteVisitProposedBy("PROVIDER")
                .onsiteVisitStatus(OnsiteVisitStatus.PENDIENTE_CLIENTE)
                .onsiteVisitProposedAt(initialSlot)
                .scheduledAt(initialSlot)
                .status(BookingStatus.SOLICITADO)
                .paymentMethod(PaymentMethod.EFECTIVO)
                .urgency(BookingUrgency.PROGRAMADO)
                .build();

        when(bookingRepository.findByIdAndClient_Id(702L, 10L)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));
        when(bookingRepository.findByProvider_IdAndScheduledAtBetweenAndStatusNotInOrderByScheduledAtAsc(
                any(), any(), any(), any())).thenReturn(List.of());
        when(providerTimeOffRepository.existsByProvider_IdAndStartAtLessThanAndEndAtGreaterThan(
                any(), any(), any())).thenReturn(false);

        // Solo hablo el prestador, el cliente aun no escribe en el chat -> bloqueado
        when(messageRepository.existsByBooking_IdAndSenderRole(702L, "CLIENT")).thenReturn(false);
        when(messageRepository.existsByBooking_IdAndSenderRole(702L, "PROVIDER")).thenReturn(true);

        assertThatThrownBy(() -> bookingService.respondOnsiteVisitByClient(
                702L, new OnsiteVisitDecisionRequest("PROPOSE_RESCHEDULE", agreedSlot, null, null, "Acordamos 4:30 pm")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("chat");

        // Ambos ya conversaron en el chat -> permite enviar propuesta al prestador
        when(messageRepository.existsByBooking_IdAndSenderRole(702L, "CLIENT")).thenReturn(true);
        bookingService.respondOnsiteVisitByClient(
                702L, new OnsiteVisitDecisionRequest("PROPOSE_RESCHEDULE", agreedSlot, null, null, "Como acordamos en chat"));

        assertThat(booking.getOnsiteVisitStatus()).isEqualTo(OnsiteVisitStatus.PENDIENTE_PRESTADOR);
        assertThat(booking.getOnsiteVisitProposedBy()).isEqualTo("CLIENT");
        assertThat(booking.getOnsiteVisitProposedAt()).isEqualTo(agreedSlot);
        verify(notificationService).notify(
                eq(providerUser), eq(booking), eq("BOOKING_ONSITE_VISIT_RESCHEDULE_PROPOSED"), anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("Visita previa: cliente puede rechazar la visita liberando el horario de la agenda del prestador")
    void respondOnsiteVisitByClient_rejectShouldReleaseSchedule() {
        authenticateAs(clientUser);

        LocalDateTime proposed = LocalDateTime.now().plusDays(2).withHour(11).withMinute(0).withSecond(0).withNano(0);
        Booking booking = Booking.builder()
                .id(703L)
                .folio("NJ-OV-703")
                .client(clientUser)
                .provider(providerProfile)
                .service(quotePriceService)
                .agreedPrice(BigDecimal.ZERO)
                .requiresOnsiteVisit(true)
                .onsiteVisitProposedBy("PROVIDER")
                .onsiteVisitStatus(OnsiteVisitStatus.PENDIENTE_CLIENTE)
                .onsiteVisitProposedAt(proposed)
                .scheduledAt(proposed)
                .scheduledEndAt(proposed.plusHours(1))
                .status(BookingStatus.SOLICITADO)
                .paymentMethod(PaymentMethod.EFECTIVO)
                .urgency(BookingUrgency.PROGRAMADO)
                .build();

        when(bookingRepository.findByIdAndClient_Id(703L, 10L)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        bookingService.respondOnsiteVisitByClient(
                703L, new OnsiteVisitDecisionRequest("REJECT", null, null, null, "Prefiero cotizacion en linea"));

        assertThat(booking.getRequiresOnsiteVisit()).isFalse();
        assertThat(booking.getOnsiteVisitStatus()).isEqualTo(OnsiteVisitStatus.RECHAZADA);
        assertThat(booking.getScheduledAt()).isNull();
        assertThat(booking.getScheduledEndAt()).isNull();
        verify(notificationService).notify(
                eq(providerUser), eq(booking), eq("BOOKING_ONSITE_VISIT_REJECTED"), anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("Visita previa: prestador puede confirmar el horario modificado por el cliente o contraproponer otro")
    void respondOnsiteVisitByProvider_acceptAndCounterPropose() {
        authenticateAs(providerUser);

        LocalDateTime clientSlot = LocalDateTime.now().plusDays(3).withHour(15).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime counterSlot = LocalDateTime.now().plusDays(4).withHour(12).withMinute(0).withSecond(0).withNano(0);
        Booking booking = Booking.builder()
                .id(704L)
                .folio("NJ-OV-704")
                .client(clientUser)
                .provider(providerProfile)
                .service(quotePriceService)
                .agreedPrice(BigDecimal.ZERO)
                .addressLine("Calle Hidalgo 50")
                .city("Monterrey")
                .requiresOnsiteVisit(true)
                .onsiteVisitProposedBy("CLIENT")
                .onsiteVisitStatus(OnsiteVisitStatus.PENDIENTE_PRESTADOR)
                .onsiteVisitProposedAt(clientSlot)
                .scheduledAt(clientSlot.minusDays(1))
                .status(BookingStatus.SOLICITADO)
                .paymentMethod(PaymentMethod.EFECTIVO)
                .urgency(BookingUrgency.PROGRAMADO)
                .build();

        when(providerProfileRepository.findByUser_Id(20L)).thenReturn(Optional.of(providerProfile));
        when(bookingRepository.findByIdAndProvider_Id(704L, 100L)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));
        when(bookingRepository.findByProvider_IdAndScheduledAtBetweenAndStatusNotInOrderByScheduledAtAsc(
                any(), any(), any(), any())).thenReturn(List.of());
        when(providerTimeOffRepository.existsByProvider_IdAndStartAtLessThanAndEndAtGreaterThan(
                any(), any(), any())).thenReturn(false);

        // Prestador confirma fecha del cliente
        bookingService.respondOnsiteVisitByProvider(
                704L, new ProviderOnsiteVisitDecisionRequest("ACCEPT", null, "Perfecto, ahi estare"));

        assertThat(booking.getOnsiteVisitStatus()).isEqualTo(OnsiteVisitStatus.CONFIRMADA);
        assertThat(booking.getScheduledAt()).isEqualTo(clientSlot);
        assertThat(booking.getScheduledEndAt()).isEqualTo(clientSlot.plusHours(1));
        verify(notificationService).notify(
                eq(clientUser), eq(booking), eq("BOOKING_ONSITE_VISIT_CONFIRMED"), anyString(), anyString(), anyString());

        // Prestador contrapropone otra fecha
        bookingService.respondOnsiteVisitByProvider(
                704L, new ProviderOnsiteVisitDecisionRequest("COUNTER_PROPOSE", counterSlot, "Mejor al mediodia"));

        assertThat(booking.getOnsiteVisitStatus()).isEqualTo(OnsiteVisitStatus.PENDIENTE_CLIENTE);
        assertThat(booking.getOnsiteVisitProposedBy()).isEqualTo("PROVIDER");
        assertThat(booking.getOnsiteVisitProposedAt()).isEqualTo(counterSlot);
        assertThat(booking.getScheduledAt()).isEqualTo(counterSlot);
        verify(notificationService).notify(
                eq(clientUser), eq(booking), eq("BOOKING_ONSITE_VISIT_PROPOSED"), anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("Gafete Digital en Visita Previa: emite PIN diferenciado y CURP enmascarada solo al confirmar visita, manteniendo telefonos ocultos (Anti-Bypass)")
    void bookingMapper_shouldExposeSecurityBadgeAndDistinctPinForConfirmedOnsiteVisitOnly() {
        clientUser.setPhone("5511112222");
        providerUser.setPhone("5533334444");
        providerProfile.setCurp("GOCA850101HDFRML09");
        providerProfile.setIsVerified(true);

        BookingMapper realMapper = new BookingMapper(reviewMapper);
        LocalDateTime visitSlot = LocalDateTime.now().plusDays(2).withHour(11).withMinute(0);

        Booking booking = Booking.builder()
                .id(805L)
                .folio("NJ-SEC-805")
                .client(clientUser)
                .provider(providerProfile)
                .service(quotePriceService)
                .agreedPrice(BigDecimal.ZERO)
                .requiresOnsiteVisit(false)
                .onsiteVisitStatus(OnsiteVisitStatus.NINGUNA)
                .status(BookingStatus.SOLICITADO)
                .paymentMethod(PaymentMethod.EFECTIVO)
                .urgency(BookingUrgency.PROGRAMADO)
                .build();

        // 1) Cliente en SOLICITADO sin visita previa: sin gafete, sin PIN, sin CURP ni telefonos
        authenticateAs(clientUser);
        BookingDetailResponse noVisit = realMapper.toDetail(booking, List.of(), List.of(), null, null);
        assertThat(noVisit.getSecurityBadgeContext()).isNull();
        assertThat(noVisit.getSecurityPin()).isNull();
        assertThat(noVisit.getProviderCurpMasked()).isNull();
        assertThat(noVisit.getProviderPhone()).isNull();
        assertThat(noVisit.getClientPhone()).isNull();

        // 2) Visita previa PENDIENTE_CLIENTE o PENDIENTE_PRESTADOR o RECHAZADA: aun sin PIN ni CURP
        booking.setRequiresOnsiteVisit(true);
        for (OnsiteVisitStatus pendingOrRejected : List.of(
                OnsiteVisitStatus.PENDIENTE_CLIENTE,
                OnsiteVisitStatus.PENDIENTE_PRESTADOR,
                OnsiteVisitStatus.RECHAZADA)) {
            booking.setOnsiteVisitStatus(pendingOrRejected);
            BookingDetailResponse resp = realMapper.toDetail(booking, List.of(), List.of(), null, null);
            assertThat(resp.getSecurityBadgeContext()).isNull();
            assertThat(resp.getSecurityPin()).isNull();
            assertThat(resp.getProviderCurpMasked()).isNull();
            assertThat(resp.getProviderPhone()).isNull();
        }

        // 3) Visita previa CONFIRMADA: habilita Gafete + PIN de visita previa + CURP enmascarada, telefonos ocultos
        booking.setOnsiteVisitStatus(OnsiteVisitStatus.CONFIRMADA);
        booking.setOnsiteVisitProposedAt(visitSlot);
        booking.setScheduledAt(visitSlot);
        BookingDetailResponse confirmedVisit = realMapper.toDetail(booking, List.of(), List.of(), null, null);
        assertThat(confirmedVisit.getSecurityBadgeContext()).isEqualTo("ONSITE_VISIT");
        assertThat(confirmedVisit.getSecurityPin()).matches("\\d{4}");
        assertThat(confirmedVisit.getProviderCurpMasked()).isEqualTo("GOCA850101******09");
        assertThat(confirmedVisit.getProviderPhone()).isNull();
        assertThat(confirmedVisit.getClientPhone()).isNull();

        String onsitePin = confirmedVisit.getSecurityPin();

        // 4) Tras enviar cotizacion (COTIZADO): el gafete de visita previa se oculta
        booking.setStatus(BookingStatus.COTIZADO);
        BookingDetailResponse quoted = realMapper.toDetail(booking, List.of(), List.of(), null, null);
        assertThat(quoted.getSecurityBadgeContext()).isNull();
        assertThat(quoted.getSecurityPin()).isNull();
        assertThat(quoted.getProviderCurpMasked()).isNull();
        assertThat(quoted.getProviderPhone()).isNull();

        // 5) Al pasar a ACEPTADO: emite PIN nuevo de ejecucion (distinto al de visita previa) y libera telefonos
        booking.setStatus(BookingStatus.ACEPTADO);
        BookingDetailResponse accepted = realMapper.toDetail(booking, List.of(), List.of(), null, null);
        assertThat(accepted.getSecurityBadgeContext()).isEqualTo("SERVICE_EXECUTION");
        assertThat(accepted.getSecurityPin()).matches("\\d{4}").isNotEqualTo(onsitePin);
        assertThat(accepted.getProviderCurpMasked()).isEqualTo("GOCA850101******09");
        assertThat(accepted.getProviderPhone()).isEqualTo("5533334444");
        assertThat(accepted.getClientPhone()).isEqualTo("5511112222");

        // 6) Visor ADMIN mantiene acceso a CURP enmascarada y telefonos incluso en SOLICITADO sin visita
        authenticateAs(adminUser);
        booking.setStatus(BookingStatus.SOLICITADO);
        booking.setRequiresOnsiteVisit(false);
        booking.setOnsiteVisitStatus(OnsiteVisitStatus.NINGUNA);
        BookingDetailResponse adminView = realMapper.toDetail(booking, List.of(), List.of(), null, null);
        assertThat(adminView.getProviderCurpMasked()).isEqualTo("GOCA850101******09");
        assertThat(adminView.getProviderPhone()).isEqualTo("5533334444");
        assertThat(adminView.getClientPhone()).isEqualTo("5511112222");
    }
}
