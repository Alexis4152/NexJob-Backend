package com.nexjob.platform.controller;

import com.nexjob.platform.dto.ApiResponse;
import com.nexjob.platform.dto.PageResponse;
import com.nexjob.platform.dto.response.AvailableSlotResponse;
import com.nexjob.platform.dto.response.BusyWindowResponse;
import com.nexjob.platform.dto.response.ProviderDetailResponse;
import com.nexjob.platform.dto.response.ProviderSummaryResponse;
import com.nexjob.platform.dto.response.VerifiedPortfolioItemResponse;
import com.nexjob.platform.service.ProviderAvailableSlotsService;
import com.nexjob.platform.service.ProviderService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Busqueda y ficha publica de prestadores: como la ama de casa encuentra y evalua a un carpintero, plomero, etc. */
@RestController
@RequestMapping("/api/public/providers")
@RequiredArgsConstructor
public class PublicProviderController {

    private final ProviderService providerService;
    private final ProviderAvailableSlotsService availableSlotsService;

    @GetMapping
    public ApiResponse<PageResponse<ProviderSummaryResponse>> search(
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) BigDecimal minRating,
            @RequestParam(required = false) Boolean verified,
            @RequestParam(required = false) Integer minExperience,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) Boolean hasPhotos,
            @RequestParam(required = false) String availability,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) String serviceType,
            @RequestParam(required = false) Double lat,
            @RequestParam(required = false) Double lng,
            @RequestParam(required = false) Double maxDistanceKm,
            @RequestParam(required = false, defaultValue = "name") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size) {
        var result = providerService.search(categoryId, q, city, minRating, verified, minExperience, minPrice, maxPrice,
                hasPhotos, availability, date, serviceType, lat, lng, maxDistanceKm, sort, PageRequest.of(page, size));
        return ApiResponse.ok(PageResponse.of(result));
    }

    @GetMapping("/{id}")
    public ApiResponse<ProviderDetailResponse> detail(@PathVariable Long id) {
        return ApiResponse.ok(providerService.getPublicDetail(id));
    }

    @GetMapping("/{id}/busy-slots")
    public ApiResponse<List<LocalDateTime>> busySlots(
            @PathVariable Long id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to) {
        return ApiResponse.ok(providerService.getBusySlots(id, from, to));
    }

    @GetMapping("/{id}/busy-windows")
    public ApiResponse<List<BusyWindowResponse>> busyWindows(
            @PathVariable Long id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to) {
        return ApiResponse.ok(providerService.getBusyWindows(id, from, to));
    }

    @GetMapping("/{id}/available-slots")
    public ApiResponse<List<AvailableSlotResponse>> availableSlots(
            @PathVariable Long id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "60") int durationMinutes,
            @RequestParam(required = false) Long ignoreBookingId) {
        return ApiResponse.ok(availableSlotsService.getAvailableSlots(id, date, durationMinutes, ignoreBookingId));
    }

    @GetMapping("/{id}/portfolio")
    public ApiResponse<List<VerifiedPortfolioItemResponse>> portfolio(
            @PathVariable Long id,
            @RequestParam(defaultValue = "24") int limit) {
        return ApiResponse.ok(providerService.getVerifiedPortfolio(id, limit));
    }
}
