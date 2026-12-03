package com.nexjob.platform.service;

import com.nexjob.platform.dto.request.ProviderInquiryCreateRequest;
import com.nexjob.platform.dto.request.ProviderInquiryReplyRequest;
import com.nexjob.platform.dto.response.ProviderInquiryResponse;
import com.nexjob.platform.entity.ProviderInquiry;
import com.nexjob.platform.entity.ProviderProfile;
import com.nexjob.platform.entity.ServiceOffering;
import com.nexjob.platform.entity.User;
import com.nexjob.platform.exception.BusinessException;
import com.nexjob.platform.exception.ResourceNotFoundException;
import com.nexjob.platform.repository.ProviderInquiryRepository;
import com.nexjob.platform.repository.ProviderProfileRepository;
import com.nexjob.platform.repository.ServiceOfferingRepository;
import com.nexjob.platform.security.SecurityUtils;
import com.nexjob.platform.util.ContactLeakSanitizer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Consultas previas de clientes hacia prestadores antes de contratar un servicio, con filtro
 * Anti-Bypass ({@link ContactLeakSanitizer}) y limite anti-spam de preguntas abiertas sin responder.
 */
@Service
@RequiredArgsConstructor
public class ProviderInquiryService {

    public static final int MAX_OPEN_INQUIRIES_PER_PROVIDER = 3;

    private final ProviderInquiryRepository inquiryRepository;
    private final ProviderProfileRepository providerProfileRepository;
    private final ServiceOfferingRepository serviceOfferingRepository;
    private final NotificationService notificationService;

    private static User requireCurrentUser() {
        User user = SecurityUtils.getCurrentUserOrNull();
        if (user == null) {
            throw new BusinessException("Debes iniciar sesion para realizar esta accion");
        }
        return user;
    }

    @Transactional
    public ProviderInquiryResponse askProvider(Long providerId, ProviderInquiryCreateRequest request) {
        User client = requireCurrentUser();
        ProviderProfile provider = providerProfileRepository.findById(providerId)
                .filter(p -> Boolean.TRUE.equals(p.getIsActive()))
                .orElseThrow(() -> new ResourceNotFoundException("Prestador no encontrado"));

        if (provider.getUser() != null && provider.getUser().getId().equals(client.getId())) {
            throw new BusinessException("No puedes enviarte consultas a tu propio perfil");
        }

        long openCount = inquiryRepository.countByProvider_IdAndClient_IdAndReplyIsNull(provider.getId(), client.getId());
        if (openCount >= MAX_OPEN_INQUIRIES_PER_PROVIDER) {
            throw new BusinessException("Ya tienes " + MAX_OPEN_INQUIRIES_PER_PROVIDER
                    + " preguntas pendientes de respuesta con este prestador. Espera su respuesta para enviar otra.");
        }

        ServiceOffering service = null;
        if (request.serviceOfferingId() != null) {
            service = serviceOfferingRepository.findById(request.serviceOfferingId())
                    .filter(s -> s.getProvider().getId().equals(provider.getId()))
                    .orElseThrow(() -> new ResourceNotFoundException("Servicio no encontrado para este prestador"));
        }

        ContactLeakSanitizer.SanitizedResult sanitized = ContactLeakSanitizer.sanitize(request.question().trim());
        ProviderInquiry saved = inquiryRepository.save(ProviderInquiry.builder()
                .provider(provider)
                .client(client)
                .service(service)
                .question(sanitized.content())
                .wasFiltered(sanitized.wasFiltered())
                .build());

        if (provider.getUser() != null) {
            String snippet = sanitized.content().length() > 90
                    ? sanitized.content().substring(0, 90) + "..."
                    : sanitized.content();
            notificationService.notify(
                    provider.getUser(),
                    null,
                    "PROVIDER_INQUIRY_RECEIVED",
                    "Nueva consulta de un cliente",
                    client.getFirstName() + " te preguntó: \"" + snippet + "\"",
                    "/prestador"
            );
        }

        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<ProviderInquiryResponse> getMyInquiriesWithProvider(Long providerId) {
        User client = requireCurrentUser();
        return inquiryRepository.findByProvider_IdAndClient_IdOrderByCreatedAtDesc(providerId, client.getId())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ProviderInquiryResponse> getProviderInbox() {
        User providerUser = requireCurrentUser();
        ProviderProfile provider = providerProfileRepository.findByUser_Id(providerUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Perfil de prestador no encontrado"));
        return inquiryRepository.findByProvider_IdOrderByCreatedAtDesc(provider.getId())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public ProviderInquiryResponse replyInquiry(Long inquiryId, ProviderInquiryReplyRequest request) {
        User providerUser = requireCurrentUser();
        ProviderProfile provider = providerProfileRepository.findByUser_Id(providerUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Perfil de prestador no encontrado"));

        ProviderInquiry inquiry = inquiryRepository.findByIdAndProvider_Id(inquiryId, provider.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Consulta no encontrada"));

        ContactLeakSanitizer.SanitizedResult sanitized = ContactLeakSanitizer.sanitize(request.reply().trim());
        inquiry.setReply(sanitized.content());
        inquiry.setRepliedAt(LocalDateTime.now());
        if (sanitized.wasFiltered()) {
            inquiry.setWasFiltered(true);
        }
        ProviderInquiry saved = inquiryRepository.save(inquiry);

        String snippet = sanitized.content().length() > 90
                ? sanitized.content().substring(0, 90) + "..."
                : sanitized.content();
        notificationService.notify(
                saved.getClient(),
                null,
                "PROVIDER_INQUIRY_REPLIED",
                provider.getBusinessName() + " respondió tu consulta",
                "\"" + snippet + "\"",
                "/prestadores/" + provider.getId()
        );

        return toResponse(saved);
    }

    private ProviderInquiryResponse toResponse(ProviderInquiry i) {
        return new ProviderInquiryResponse(
                i.getId(),
                i.getProvider().getId(),
                i.getProvider().getBusinessName(),
                i.getClient().getId(),
                i.getClient().getFirstName(),
                i.getService() != null ? i.getService().getId() : null,
                i.getService() != null ? i.getService().getTitle() : null,
                i.getQuestion(),
                i.getWasFiltered(),
                i.getReply(),
                i.getRepliedAt(),
                i.getCreatedAt()
        );
    }
}
