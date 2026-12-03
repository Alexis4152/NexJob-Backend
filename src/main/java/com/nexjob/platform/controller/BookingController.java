package com.nexjob.platform.controller;

import com.nexjob.platform.dto.ApiResponse;
import com.nexjob.platform.dto.PageResponse;
import com.nexjob.platform.dto.request.AcceptQuoteRequest;
import com.nexjob.platform.dto.request.BookingCancelRequest;
import com.nexjob.platform.dto.request.BookingMessageRequest;
import com.nexjob.platform.dto.request.BookingRequest;
import com.nexjob.platform.dto.request.ExtraChargeDecisionRequest;
import com.nexjob.platform.dto.request.OnsiteVisitDecisionRequest;
import com.nexjob.platform.dto.request.QuoteRevisionRequest;
import com.nexjob.platform.dto.request.RescheduleDecisionRequest;
import com.nexjob.platform.dto.request.ReviewRequest;
import com.nexjob.platform.dto.response.BookingDetailResponse;
import com.nexjob.platform.dto.response.BookingMessageResponse;
import com.nexjob.platform.dto.response.BookingSummaryResponse;
import com.nexjob.platform.dto.response.ReviewResponse;
import com.nexjob.platform.service.BookingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * Flujo de contratacion visto por el cliente y canal de mensajeria interna compartido entre
 * cliente, prestador asignado y administrador.
 */
@RestController
@RequestMapping("/api/bookings")
@RequiredArgsConstructor
public class BookingController {

    private final BookingService bookingService;

    @PostMapping
    public ResponseEntity<ApiResponse<BookingDetailResponse>> create(@Valid @RequestBody BookingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(bookingService.create(request), "Solicitud enviada al prestador"));
    }

    @GetMapping("/mine")
    public ApiResponse<PageResponse<BookingSummaryResponse>> mine(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(PageResponse.of(bookingService.getMine(PageRequest.of(page, size))));
    }

    @GetMapping("/{id}")
    public ApiResponse<BookingDetailResponse> detail(@PathVariable Long id) {
        return ApiResponse.ok(bookingService.getMineDetail(id));
    }

    @GetMapping("/{id}/messages")
    public ApiResponse<List<BookingMessageResponse>> listMessages(@PathVariable Long id) {
        return ApiResponse.ok(bookingService.listMessages(id));
    }

    @PostMapping("/{id}/messages")
    public ResponseEntity<ApiResponse<BookingMessageResponse>> sendMessage(
            @PathVariable Long id,
            @Valid @RequestBody BookingMessageRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(bookingService.sendMessage(id, request), "Mensaje enviado"));
    }

    @PostMapping(value = "/{id}/messages/image", consumes = "multipart/form-data")
    public ResponseEntity<ApiResponse<BookingMessageResponse>> sendMessageWithImage(
            @PathVariable Long id,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "content", required = false) String content) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(bookingService.sendMessageWithImage(id, file, content), "Imagen enviada al chat"));
    }

    @PostMapping(value = "/{id}/reference-image", consumes = "multipart/form-data")
    public ApiResponse<BookingDetailResponse> uploadReferenceImage(@PathVariable Long id, @RequestParam("file") MultipartFile file) {
        return ApiResponse.ok(bookingService.uploadReferenceImage(id, file), "Foto de referencia agregada");
    }

    @PostMapping("/{id}/quote/accept")
    public ApiResponse<BookingDetailResponse> acceptQuote(@PathVariable Long id, @Valid @RequestBody AcceptQuoteRequest request) {
        return ApiResponse.ok(bookingService.acceptQuote(id, request), "Cotizacion aceptada");
    }

    @PostMapping("/{id}/quote/reject")
    public ApiResponse<BookingDetailResponse> rejectQuote(@PathVariable Long id, @RequestBody(required = false) BookingCancelRequest request) {
        String reason = request == null ? null : request.getReason();
        return ApiResponse.ok(bookingService.rejectQuote(id, reason), "Cotizacion rechazada");
    }

    @PatchMapping("/{id}/quote/request-revision")
    public ApiResponse<BookingDetailResponse> requestQuoteRevision(
            @PathVariable Long id,
            @Valid @RequestBody QuoteRevisionRequest request) {
        return ApiResponse.ok(
                bookingService.requestQuoteRevision(id, request),
                "Solicitud de ajuste enviada al prestador");
    }

    @PostMapping("/{id}/extra-charge/respond")
    public ApiResponse<BookingDetailResponse> respondExtraCharge(
            @PathVariable Long id,
            @Valid @RequestBody ExtraChargeDecisionRequest request) {
        String msg = Boolean.TRUE.equals(request.getApproved())
                ? "Cargo adicional autorizado"
                : "Cargo adicional rechazado";
        return ApiResponse.ok(bookingService.respondExtraCharge(id, request), msg);
    }

    @PostMapping("/{id}/reschedule/respond")
    public ApiResponse<BookingDetailResponse> respondReschedule(
            @PathVariable Long id,
            @Valid @RequestBody RescheduleDecisionRequest request) {
        String msg = Boolean.TRUE.equals(request.approved())
                ? "Nuevo horario aprobado"
                : "Cambio de horario rechazado";
        return ApiResponse.ok(bookingService.respondReschedule(id, request), msg);
    }

    @PostMapping("/{id}/onsite-visit/respond")
    public ApiResponse<BookingDetailResponse> respondOnsiteVisit(
            @PathVariable Long id,
            @Valid @RequestBody OnsiteVisitDecisionRequest request) {
        String decision = request.decision() != null ? request.decision().trim().toUpperCase() : "";
        String msg = switch (decision) {
            case "ACCEPT" -> "Visita previa confirmada";
            case "PROPOSE_RESCHEDULE" -> "Nueva fecha y hora propuesta al prestador para confirmacion";
            case "REJECT" -> "Visita previa rechazada";
            default -> "Respuesta registrada";
        };
        return ApiResponse.ok(bookingService.respondOnsiteVisitByClient(id, request), msg);
    }

    @PatchMapping("/{id}/cancel")
    public ApiResponse<BookingDetailResponse> cancel(@PathVariable Long id, @RequestBody(required = false) BookingCancelRequest request) {
        String reason = request == null ? null : request.getReason();
        return ApiResponse.ok(bookingService.cancel(id, reason), "Contratacion cancelada");
    }

    @PostMapping(value = "/{id}/approve", consumes = "multipart/form-data")
    public ApiResponse<BookingDetailResponse> approve(@PathVariable Long id,
                                                        @RequestParam(required = false) String cardNumber,
                                                        @RequestParam(value = "file", required = false) MultipartFile proofFile) {
        return ApiResponse.ok(bookingService.approveAndReleasePayment(id, cardNumber, proofFile), "Servicio validado y pago liberado");
    }

    @PostMapping(value = "/{id}/dispute", consumes = "multipart/form-data")
    public ApiResponse<BookingDetailResponse> openDispute(
            @PathVariable Long id,
            @RequestParam("reason") String reason,
            @RequestParam(value = "file", required = false) MultipartFile evidenceFile) {
        return ApiResponse.ok(
                bookingService.openDispute(id, reason, evidenceFile),
                "Disputa abierta en custodia. Soporte NexJob mediara el caso.");
    }

    @PostMapping("/{id}/review")
    public ApiResponse<ReviewResponse> review(@PathVariable Long id, @Valid @RequestBody ReviewRequest request) {
        return ApiResponse.ok(bookingService.addReview(id, request.rating(), request.comment()), "Gracias por tu resena");
    }
}
