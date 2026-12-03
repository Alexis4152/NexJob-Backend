package com.nexjob.platform.security;

import com.nexjob.platform.dto.request.ProviderInquiryCreateRequest;
import com.nexjob.platform.dto.response.AvailableSlotResponse;
import com.nexjob.platform.entity.Booking;
import com.nexjob.platform.entity.ProviderInquiry;
import com.nexjob.platform.entity.ProviderProfile;
import com.nexjob.platform.entity.ProviderTimeOff;
import com.nexjob.platform.entity.RefreshToken;
import com.nexjob.platform.entity.Role;
import com.nexjob.platform.entity.User;
import com.nexjob.platform.enums.BookingStatus;
import com.nexjob.platform.enums.RoleName;
import com.nexjob.platform.enums.ServiceDays;
import com.nexjob.platform.enums.ServiceHours;
import com.nexjob.platform.exception.BusinessException;
import com.nexjob.platform.repository.BookingRepository;
import com.nexjob.platform.repository.ProviderInquiryRepository;
import com.nexjob.platform.repository.ProviderProfileRepository;
import com.nexjob.platform.repository.ProviderTimeOffRepository;
import com.nexjob.platform.repository.RefreshTokenRepository;
import com.nexjob.platform.repository.ServiceOfferingRepository;
import com.nexjob.platform.service.NotificationService;
import com.nexjob.platform.service.ProviderAvailableSlotsService;
import com.nexjob.platform.service.ProviderInquiryService;
import com.nexjob.platform.service.RefreshTokenService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EvolutionSecurityAndFeaturesTest {

    @Mock private RefreshTokenRepository refreshTokenRepository;
    @Mock private ProviderProfileRepository providerProfileRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private ProviderTimeOffRepository providerTimeOffRepository;
    @Mock private ProviderInquiryRepository inquiryRepository;
    @Mock private ServiceOfferingRepository serviceOfferingRepository;
    @Mock private NotificationService notificationService;

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("RateLimitFilter: bloquea con 429 Too Many Requests y Retry-After al exceder limite de login")
    void rateLimitFilter_shouldEnforce429OnLogin() throws Exception {
        RateLimitFilter filter = new RateLimitFilter();
        filter.setEnabled(true);

        for (int i = 0; i < 10; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
            req.setRemoteAddr("198.51.100.42");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }

        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/auth/login");
        blockedReq.setRemoteAddr("198.51.100.42");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blockedReq, blockedRes, new MockFilterChain());

        assertThat(blockedRes.getStatus()).isEqualTo(429);
        assertThat(blockedRes.getHeader("Retry-After")).isNotBlank();
        assertThat(blockedRes.getContentAsString()).contains("rate-limit-exceeded");
    }

    @Test
    @DisplayName("CorrelationIdFilter: propaga X-Request-Id valido o genera UUID cuando falta")
    void correlationIdFilter_shouldPropagateOrGenerateHeader() throws Exception {
        CorrelationIdFilter filter = new CorrelationIdFilter();

        MockHttpServletRequest reqWithId = new MockHttpServletRequest("GET", "/api/public/categories");
        reqWithId.addHeader(CorrelationIdFilter.REQUEST_ID_HEADER, "req-test-1234");
        MockHttpServletResponse res1 = new MockHttpServletResponse();
        filter.doFilter(reqWithId, res1, new MockFilterChain());
        assertThat(res1.getHeader(CorrelationIdFilter.REQUEST_ID_HEADER)).isEqualTo("req-test-1234");

        MockHttpServletRequest reqWithoutId = new MockHttpServletRequest("GET", "/api/public/categories");
        MockHttpServletResponse res2 = new MockHttpServletResponse();
        filter.doFilter(reqWithoutId, res2, new MockFilterChain());
        assertThat(res2.getHeader(CorrelationIdFilter.REQUEST_ID_HEADER)).isNotBlank();
    }

    @Test
    @DisplayName("KycUrlSigner: firma y verifica comprobantes privados en /uploads/payment-proofs/ y /uploads/disputes/")
    void urlSigner_shouldSignAndVerifyPaymentProofsAndDisputes() {
        KycUrlSigner signer = new KycUrlSigner();
        ReflectionTestUtils.setField(signer, "secret", "test-secret-key-nexjob-2026");

        String signedProof = signer.signPrivateUrlIfNeeded("/uploads/payment-proofs/comprobante-1.png");
        assertThat(signedProof).contains("/uploads/payment-proofs/comprobante-1.png?exp=").contains("&sig=");

        String query = signedProof.substring(signedProof.indexOf('?') + 1);
        String[] parts = query.split("&");
        long exp = Long.parseLong(parts[0].split("=")[1]);
        String sig = parts[1].split("=")[1];

        assertThat(signer.verifyScoped("payment-proofs", "comprobante-1.png", exp, sig)).isTrue();
        assertThat(signer.verifyScoped("disputes", "comprobante-1.png", exp, sig)).isFalse();
        assertThat(signer.verifyScoped("payment-proofs", "otro.png", exp, sig)).isFalse();
    }

    @Test
    @DisplayName("RefreshTokenService: rota token valido y revoca toda la familia al detectar reutilizacion")
    void refreshTokenService_shouldRotateAndRevokeFamilyOnReuse() {
        RefreshTokenService service = new RefreshTokenService(refreshTokenRepository);

        User activeUser = User.builder()
                .id(11L)
                .email("cliente@demo.com")
                .isActive(true)
                .role(Role.builder().name(RoleName.CLIENT).build())
                .build();

        String raw = "opaque-refresh-token-value";
        RefreshToken stored = RefreshToken.builder()
                .id(1L)
                .user(activeUser)
                .familyId("fam-001")
                .tokenHash(RefreshTokenService.sha256(raw))
                .expiresAt(LocalDateTime.now().plusDays(5))
                .build();

        when(refreshTokenRepository.findByTokenHash(RefreshTokenService.sha256(raw))).thenReturn(Optional.of(stored));
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        var rotated = service.rotate(raw, "JUnit", "127.0.0.1");
        assertThat(rotated.rawToken()).isNotBlank().isNotEqualTo(raw);
        assertThat(stored.isRevoked()).isTrue();
        assertThat(stored.getReplacedByHash()).isNotBlank();

        // Reutilizar el token ya rotado/revocado debe revocar toda la familia
        assertThatThrownBy(() -> service.rotate(raw, "Attacker", "203.0.113.5"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("revocada");
        verify(refreshTokenRepository).revokeFamily(eq("fam-001"), any(LocalDateTime.class));
    }

    @Test
    @DisplayName("ProviderAvailableSlotsService: cruza horario laboral, citas activas y dias libres del prestador")
    void availableSlots_shouldMarkBusyAndTimeOffSlotsUnavailable() {
        ProviderAvailableSlotsService service = new ProviderAvailableSlotsService(
                providerProfileRepository, bookingRepository, providerTimeOffRepository);

        ProviderProfile provider = ProviderProfile.builder()
                .id(50L)
                .businessName("Electricidad Ruiz")
                .serviceDays(ServiceDays.LUN_VIE)
                .serviceHours(ServiceHours.H09_18)
                .build();

        LocalDate nextMonday = LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.MONDAY));
        Booking existingBooking = Booking.builder()
                .id(901L)
                .scheduledAt(nextMonday.atTime(10, 0))
                .scheduledEndAt(nextMonday.atTime(12, 0))
                .status(BookingStatus.ACEPTADO)
                .build();
        ProviderTimeOff lunchBreak = ProviderTimeOff.builder()
                .id(1L)
                .startAt(nextMonday.atTime(14, 0))
                .endAt(nextMonday.atTime(15, 0))
                .reason("Comida")
                .build();

        when(providerProfileRepository.findById(50L)).thenReturn(Optional.of(provider));
        when(bookingRepository.findByProvider_IdAndScheduledAtBetweenAndStatusNotInOrderByScheduledAtAsc(
                eq(50L), any(), any(), any())).thenReturn(List.of(existingBooking));
        when(providerTimeOffRepository.findByProvider_IdAndEndAtGreaterThanEqualAndStartAtLessThanEqualOrderByStartAtAsc(
                eq(50L), any(), any())).thenReturn(List.of(lunchBreak));

        List<AvailableSlotResponse> slots = service.getAvailableSlots(50L, nextMonday, 60, null);
        assertThat(slots).isNotEmpty();
        assertThat(slots).anyMatch(s -> "09:00".equals(s.label()) && s.available());
        assertThat(slots).anyMatch(s -> "10:00".equals(s.label()) && !s.available());
        assertThat(slots).anyMatch(s -> "11:00".equals(s.label()) && !s.available());
        assertThat(slots).anyMatch(s -> "14:00".equals(s.label()) && !s.available() && "Comida".equals(s.reason()));
        assertThat(slots).anyMatch(s -> "15:00".equals(s.label()) && s.available());

        // Domingo no laboral para LUN_VIE debe devolver lista vacia
        LocalDate nextSunday = nextMonday.with(TemporalAdjusters.next(DayOfWeek.SUNDAY));
        assertThat(service.getAvailableSlots(50L, nextSunday, 60, null)).isEmpty();
    }

    @Test
    @DisplayName("ProviderInquiryService: filtra telefonos (Anti-Bypass) y aplica limite anti-spam")
    void providerInquiry_shouldSanitizeContactInfoAndLimitOpenQuestions() {
        ProviderInquiryService service = new ProviderInquiryService(
                inquiryRepository, providerProfileRepository, serviceOfferingRepository, notificationService);

        User client = User.builder()
                .id(10L).firstName("Ana").lastName("Gomez")
                .role(Role.builder().name(RoleName.CLIENT).build()).build();
        User providerUser = User.builder()
                .id(20L).firstName("Carlos").lastName("Ruiz")
                .role(Role.builder().name(RoleName.PROVIDER).build()).build();
        ProviderProfile provider = ProviderProfile.builder()
                .id(100L).user(providerUser).businessName("Electricidad Ruiz").isActive(true).build();

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(client, null, client.getAuthorities()));

        when(providerProfileRepository.findById(100L)).thenReturn(Optional.of(provider));
        when(inquiryRepository.countByProvider_IdAndClient_IdAndReplyIsNull(100L, 10L)).thenReturn(0L);
        when(inquiryRepository.save(any(ProviderInquiry.class))).thenAnswer(inv -> {
            ProviderInquiry saved = inv.getArgument(0);
            saved.setId(500L);
            return saved;
        });

        var resp = service.askProvider(100L, new ProviderInquiryCreateRequest(
                null, "Hola, manejas garantia? Marcamé al 5512345678 por favor"));

        assertThat(resp.wasFiltered()).isTrue();
        assertThat(resp.question()).doesNotContain("5512345678");
        verify(notificationService).notify(eq(providerUser), eq(null), eq("PROVIDER_INQUIRY_RECEIVED"), anyString(), anyString(), anyString());

        // Con 3 preguntas abiertas sin responder, bloquea spam
        when(inquiryRepository.countByProvider_IdAndClient_IdAndReplyIsNull(100L, 10L)).thenReturn(3L);
        assertThatThrownBy(() -> service.askProvider(100L, new ProviderInquiryCreateRequest(null, "Otra pregunta")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("pendientes de respuesta");
    }
}
