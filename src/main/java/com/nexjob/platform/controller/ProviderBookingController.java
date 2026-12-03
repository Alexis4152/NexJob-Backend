package com.nexjob.platform.controller;

import com.nexjob.platform.dto.ApiResponse;
import com.nexjob.platform.dto.request.BookingQuoteRequest;
import com.nexjob.platform.dto.request.BookingRescheduleRequest;
import com.nexjob.platform.dto.request.BookingStatusUpdateRequest;
import com.nexjob.platform.dto.request.ExtraChargeRequest;
import com.nexjob.platform.dto.request.OnsiteVisitProposalRequest;
import com.nexjob.platform.dto.request.ProviderOnsiteVisitDecisionRequest;
import com.nexjob.platform.dto.request.ProviderTimeOffRequest;
import com.nexjob.platform.dto.response.BookingDetailResponse;
import com.nexjob.platform.dto.response.BookingSummaryResponse;
import com.nexjob.platform.dto.response.ProviderTimeOffResponse;
import com.nexjob.platform.enums.EvidenceStage;
import com.nexjob.platform.service.BookingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Tablero Kanban y agenda del prestador: {@code GET /bookings} regresa todas sus contrataciones,
 * {@code /calendar} y {@code /time-off} administran su calendario de visitas y bloqueo de dias libres.
 */
@RestController
@RequestMapping("/api/provider/bookings")
@RequiredArgsConstructor
public class ProviderBookingController {

    private final BookingService bookingService;

    @GetMapping
    public ApiResponse<List<BookingSummaryResponse>> board() {
        return ApiResponse.ok(bookingService.getProviderBoard());
    }

    @GetMapping("/calendar")
    public ApiResponse<List<BookingSummaryResponse>> calendar(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to) {
        return ApiResponse.ok(bookingService.getProviderCalendar(from, to));
    }

    @GetMapping("/time-off")
    public ApiResponse<List<ProviderTimeOffResponse>> listTimeOff(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to) {
        return ApiResponse.ok(bookingService.getProviderTimeOff(from, to));
    }

    @PostMapping("/time-off")
    public ResponseEntity<ApiResponse<ProviderTimeOffResponse>> createTimeOff(
            @Valid @RequestBody ProviderTimeOffRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(bookingService.createProviderTimeOff(request), "Horario bloqueado en tu agenda"));
    }

    @DeleteMapping("/time-off/{timeOffId}")
    public ApiResponse<Void> deleteTimeOff(@PathVariable Long timeOffId) {
        bookingService.deleteProviderTimeOff(timeOffId);
        return ApiResponse.ok(null, "Bloqueo eliminado de tu agenda");
    }

    @GetMapping("/{id}")
    public ApiResponse<BookingDetailResponse> detail(@PathVariable Long id) {
        return ApiResponse.ok(bookingService.getProviderDetail(id));
    }

    @PatchMapping("/{id}/status")
    public ApiResponse<BookingDetailResponse> updateStatus(@PathVariable Long id, @Valid @RequestBody BookingStatusUpdateRequest request) {
        return ApiResponse.ok(bookingService.updateStatus(id, request.getNewStatus(), request.getNote()), "Estado actualizado");
    }

    @PostMapping("/{id}/quote")
    public ApiResponse<BookingDetailResponse> submitQuote(@PathVariable Long id, @Valid @RequestBody BookingQuoteRequest request) {
        return ApiResponse.ok(bookingService.submitQuote(id, request), "Cotizacion enviada al cliente");
    }

    @PostMapping("/{id}/request-onsite-visit")
    public ApiResponse<BookingDetailResponse> requestOnsiteVisit(
            @PathVariable Long id,
            @Valid @RequestBody OnsiteVisitProposalRequest request) {
        return ApiResponse.ok(bookingService.requestOnsiteVisit(id, request), "Propuesta de visita de evaluacion enviada al cliente");
    }

    @PostMapping("/{id}/onsite-visit/respond")
    public ApiResponse<BookingDetailResponse> respondOnsiteVisit(
            @PathVariable Long id,
            @Valid @RequestBody ProviderOnsiteVisitDecisionRequest request) {
        String decision = request.decision() != null ? request.decision().trim().toUpperCase() : "";
        String msg = "COUNTER_PROPOSE".equals(decision)
                ? "Nueva fecha y hora propuesta al cliente"
                : "Fecha y hora de visita previa confirmada";
        return ApiResponse.ok(bookingService.respondOnsiteVisitByProvider(id, request), msg);
    }

    @PostMapping("/{id}/extra-charge")
    public ApiResponse<BookingDetailResponse> requestExtraCharge(
            @PathVariable Long id,
            @Valid @RequestBody ExtraChargeRequest request) {
        return ApiResponse.ok(bookingService.requestExtraCharge(id, request), "Solicitud de cargo adicional enviada al cliente");
    }

    @PostMapping("/{id}/reschedule")
    public ApiResponse<BookingDetailResponse> requestReschedule(
            @PathVariable Long id,
            @Valid @RequestBody BookingRescheduleRequest request) {
        return ApiResponse.ok(bookingService.requestReschedule(id, request), "Propuesta de nuevo horario enviada al cliente");
    }

    @PostMapping(value = "/{id}/evidence", consumes = "multipart/form-data")
    public ApiResponse<BookingDetailResponse> addEvidence(@PathVariable Long id,
                                                            @RequestParam("file") MultipartFile file,
                                                            @RequestParam(required = false) String description,
                                                            @RequestParam(required = false) EvidenceStage stage) {
        return ApiResponse.ok(bookingService.addEvidence(id, file, description, stage), "Evidencia subida");
    }
}
