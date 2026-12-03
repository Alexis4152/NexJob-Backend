package com.nexjob.platform.service.impl;

import com.nexjob.platform.dto.request.QuoteSubmitRequest;
import com.nexjob.platform.entity.Booking;
import com.nexjob.platform.entity.BookingStatusHistory;
import com.nexjob.platform.entity.Category;
import com.nexjob.platform.entity.ProviderProfile;
import com.nexjob.platform.entity.Quote;
import com.nexjob.platform.entity.QuoteRequest;
import com.nexjob.platform.entity.QuoteRequestRecipient;
import com.nexjob.platform.entity.Role;
import com.nexjob.platform.entity.ServiceOffering;
import com.nexjob.platform.entity.User;
import com.nexjob.platform.enums.BookingStatus;
import com.nexjob.platform.enums.BookingUrgency;
import com.nexjob.platform.enums.DurationUnit;
import com.nexjob.platform.enums.PaymentMethod;
import com.nexjob.platform.enums.PriceType;
import com.nexjob.platform.enums.QuoteRequestStatus;
import com.nexjob.platform.enums.QuoteStatus;
import com.nexjob.platform.enums.RoleName;
import com.nexjob.platform.exception.BusinessException;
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
import com.nexjob.platform.service.FileStorageService;
import com.nexjob.platform.service.NotificationService;
import com.nexjob.platform.service.PostalCodeLookupService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QuoteRequestServiceImplTest {

    @Mock private QuoteRequestRepository quoteRequestRepository;
    @Mock private QuoteRequestRecipientRepository recipientRepository;
    @Mock private QuoteRepository quoteRepository;
    @Mock private ProviderProfileRepository providerProfileRepository;
    @Mock private CategoryRepository categoryRepository;
    @Mock private ServiceOfferingRepository serviceOfferingRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private BookingStatusHistoryRepository bookingStatusHistoryRepository;
    @Mock private ProviderTimeOffRepository providerTimeOffRepository;
    @Mock private FileStorageService fileStorageService;
    @Mock private NotificationService notificationService;
    @Mock private PostalCodeLookupService postalCodeLookupService;
    @Mock private QuoteMapper quoteMapper;
    @Mock private BookingMapper bookingMapper;

    @InjectMocks
    private QuoteRequestServiceImpl quoteRequestService;

    private User clientUser;
    private User provider1User;
    private User provider2User;
    private ProviderProfile provider1;
    private ProviderProfile provider2Replacement;
    private Category category;

    @BeforeEach
    void setUp() {
        clientUser = User.builder()
                .id(10L)
                .email("cliente@nexjob.mx")
                .firstName("Ana")
                .lastName("Lopez")
                .role(Role.builder().id(1L).name(RoleName.CLIENT).build())
                .build();

        provider1User = User.builder()
                .id(20L)
                .email("prov1@nexjob.mx")
                .firstName("Pedro")
                .lastName("Gomez")
                .role(Role.builder().id(2L).name(RoleName.PROVIDER).build())
                .build();

        provider2User = User.builder()
                .id(21L)
                .email("prov2@nexjob.mx")
                .firstName("Luis")
                .lastName("Ramirez")
                .role(Role.builder().id(2L).name(RoleName.PROVIDER).build())
                .build();

        provider1 = ProviderProfile.builder()
                .id(100L)
                .user(provider1User)
                .businessName("Plomeria Pedro")
                .city("CDMX")
                .build();

        provider2Replacement = ProviderProfile.builder()
                .id(101L)
                .user(provider2User)
                .businessName("Plomeria Luis")
                .city("CDMX")
                .build();

        category = Category.builder()
                .id(5L)
                .name("Plomeria")
                .slug("plomeria")
                .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(User user) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of())
        );
    }

    @Test
    @DisplayName("Relevo automatico: cuando un prestador declina una QuoteRequest ABIERTA, se invita al siguiente disponible")
    @SuppressWarnings("unchecked")
    void decline_shouldReplenishWithNextAvailableProvider() {
        authenticateAs(provider1User);

        QuoteRequest qr = QuoteRequest.builder()
                .id(700L)
                .client(clientUser)
                .category(category)
                .description("Fuga en lavabo")
                .city("CDMX")
                .status(QuoteRequestStatus.ABIERTA)
                .build();

        QuoteRequestRecipient rec1 = QuoteRequestRecipient.builder()
                .id(1L)
                .quoteRequest(qr)
                .provider(provider1)
                .declined(false)
                .build();

        when(providerProfileRepository.findByUser_Id(20L)).thenReturn(Optional.of(provider1));
        when(recipientRepository.findByQuoteRequest_IdAndProvider_Id(700L, 100L)).thenReturn(Optional.of(rec1));
        when(quoteRepository.findByQuoteRequest_IdAndProvider_Id(700L, 100L)).thenReturn(Optional.empty());
        when(recipientRepository.findByQuoteRequest_IdOrderByCreatedAtAsc(700L)).thenReturn(List.of(rec1));
        when(providerProfileRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(provider1, provider2Replacement)));

        quoteRequestService.decline(700L);

        assertThat(rec1.getDeclined()).isTrue();
        ArgumentCaptor<QuoteRequestRecipient> savedCaptor = ArgumentCaptor.forClass(QuoteRequestRecipient.class);
        verify(recipientRepository, times(2)).save(savedCaptor.capture());

        List<QuoteRequestRecipient> allSaved = savedCaptor.getAllValues();
        QuoteRequestRecipient replacement = allSaved.get(1);
        assertThat(replacement.getProvider().getId()).isEqualTo(101L);
        assertThat(replacement.getDeclined()).isFalse();
        verify(notificationService).notify(eq(provider2User), eq(null), eq("QUOTE_REQUEST_CREATED"), any(), any(), any());
    }

    @Test
    @DisplayName("Adjudicacion: choose transfiere referenceImageUrl, calcula scheduledEndAt y valida traslape de agenda")
    void choose_shouldTransferReferenceImageAndCalculateEndAtAndCheckOverlap() {
        authenticateAs(clientUser);

        ServiceOffering service = ServiceOffering.builder()
                .id(50L)
                .provider(provider1)
                .category(category)
                .title("Reparacion de fuga")
                .priceType(PriceType.COTIZACION)
                .estimatedDurationValue(90)
                .estimatedDurationUnit(DurationUnit.MINUTOS)
                .build();

        QuoteRequest qr = QuoteRequest.builder()
                .id(701L)
                .client(clientUser)
                .category(category)
                .description("Fuga en tuberia de cobre")
                .addressLine("Calle 10")
                .city("CDMX")
                .referenceImageUrl("/uploads/bookings/fuga-123.jpg")
                .paymentMethod(PaymentMethod.EFECTIVO)
                .urgency(BookingUrgency.URGENTE)
                .status(QuoteRequestStatus.ABIERTA)
                .build();

        LocalDateTime availableAt = LocalDateTime.now().plusDays(1).withHour(12).withMinute(0).withSecond(0).withNano(0);
        Quote quote = Quote.builder()
                .id(801L)
                .quoteRequest(qr)
                .provider(provider1)
                .serviceOffering(service)
                .price(new BigDecimal("850.00"))
                .availableAt(availableAt)
                .note("Incluye soldadura y conexiones")
                .status(QuoteStatus.ENVIADA)
                .build();

        when(quoteRequestRepository.findByIdAndClient_Id(701L, 10L)).thenReturn(Optional.of(qr));
        when(quoteRepository.findByIdAndQuoteRequest_Id(801L, 701L)).thenReturn(Optional.of(quote));
        when(bookingRepository.existsByProvider_IdAndScheduledAtAndStatusNotIn(any(), any(), any())).thenReturn(false);

        // 1) Escenario con traslape de horario en la agenda del prestador
        Booking conflicting = Booking.builder()
                .id(999L)
                .scheduledAt(availableAt.minusMinutes(30))
                .scheduledEndAt(availableAt.plusMinutes(60))
                .status(BookingStatus.ACEPTADO)
                .build();
        when(bookingRepository.findByProvider_IdAndScheduledAtBetweenAndStatusNotInOrderByScheduledAtAsc(
                any(), any(), any(), any())).thenReturn(List.of(conflicting));

        assertThatThrownBy(() -> quoteRequestService.choose(701L, 801L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("se traslapa con otro servicio");

        // 2) Escenario sin traslape: crea el Booking con referenceImageUrl y scheduledEndAt (90 min)
        when(bookingRepository.findByProvider_IdAndScheduledAtBetweenAndStatusNotInOrderByScheduledAtAsc(
                any(), any(), any(), any())).thenReturn(List.of());
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> {
            Booking b = inv.getArgument(0);
            b.setId(1000L);
            return b;
        });
        when(bookingStatusHistoryRepository.save(any(BookingStatusHistory.class))).thenAnswer(inv -> inv.getArgument(0));
        when(quoteRepository.findByQuoteRequest_IdAndStatus(701L, QuoteStatus.ENVIADA)).thenReturn(List.of());

        quoteRequestService.choose(701L, 801L);

        ArgumentCaptor<Booking> bookingCaptor = ArgumentCaptor.forClass(Booking.class);
        verify(bookingRepository).save(bookingCaptor.capture());
        Booking createdBooking = bookingCaptor.getValue();

        assertThat(createdBooking.getReferenceImageUrl()).isEqualTo("/uploads/bookings/fuga-123.jpg");
        assertThat(createdBooking.getScheduledAt()).isEqualTo(availableAt);
        assertThat(createdBooking.getScheduledEndAt()).isEqualTo(availableAt.plusMinutes(90));
        assertThat(createdBooking.getQuoteTotal()).isEqualByComparingTo("850.00");
    }

    @Test
    @DisplayName("Cotizacion directa: rechaza precios negativos, en cero o con mas de 2 decimales")
    void submitQuote_shouldRejectInvalidPrices() {
        authenticateAs(provider1User);

        QuoteRequest qr = QuoteRequest.builder()
                .id(702L)
                .client(clientUser)
                .category(category)
                .description("Cambio de llave de paso")
                .city("CDMX")
                .status(QuoteRequestStatus.ABIERTA)
                .build();

        QuoteRequestRecipient rec = QuoteRequestRecipient.builder()
                .id(2L)
                .quoteRequest(qr)
                .provider(provider1)
                .declined(false)
                .build();

        when(providerProfileRepository.findByUser_Id(20L)).thenReturn(Optional.of(provider1));
        when(recipientRepository.findByQuoteRequest_IdAndProvider_Id(702L, 100L)).thenReturn(Optional.of(rec));
        when(quoteRepository.findByQuoteRequest_IdAndProvider_Id(702L, 100L)).thenReturn(Optional.empty());

        QuoteSubmitRequest negPrice = new QuoteSubmitRequest();
        negPrice.setServiceOfferingId(50L);
        negPrice.setPrice(new BigDecimal("-100.00"));
        negPrice.setAvailableAt(LocalDateTime.now().plusDays(1));
        assertThatThrownBy(() -> quoteRequestService.submitQuote(702L, negPrice))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("no puede ser negativo");

        QuoteSubmitRequest zeroPrice = new QuoteSubmitRequest();
        zeroPrice.setServiceOfferingId(50L);
        zeroPrice.setPrice(BigDecimal.ZERO);
        zeroPrice.setAvailableAt(LocalDateTime.now().plusDays(1));
        assertThatThrownBy(() -> quoteRequestService.submitQuote(702L, zeroPrice))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("mayor a $0.00 MXN");

        QuoteSubmitRequest highPrecision = new QuoteSubmitRequest();
        highPrecision.setServiceOfferingId(50L);
        highPrecision.setPrice(new BigDecimal("450.123"));
        highPrecision.setAvailableAt(LocalDateTime.now().plusDays(1));
        assertThatThrownBy(() -> quoteRequestService.submitQuote(702L, highPrecision))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("hasta 2 decimales");
    }
}
