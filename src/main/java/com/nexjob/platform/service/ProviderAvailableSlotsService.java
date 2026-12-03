package com.nexjob.platform.service;

import com.nexjob.platform.dto.response.AvailableSlotResponse;
import com.nexjob.platform.entity.Booking;
import com.nexjob.platform.entity.ProviderProfile;
import com.nexjob.platform.entity.ProviderTimeOff;
import com.nexjob.platform.enums.BookingStatus;
import com.nexjob.platform.enums.ServiceDays;
import com.nexjob.platform.enums.ServiceHours;
import com.nexjob.platform.exception.ResourceNotFoundException;
import com.nexjob.platform.repository.BookingRepository;
import com.nexjob.platform.repository.ProviderProfileRepository;
import com.nexjob.platform.repository.ProviderTimeOffRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Calcula los bloques horarios reales disponibles de un prestador para una fecha dada cruzando:
 * <ul>
 *   <li>Dias y horario laboral del prestador ({@link ServiceDays}, {@link ServiceHours})</li>
 *   <li>Contrataciones activas existentes ({@link BookingStatus#SLOT_RELEASED} excluidas)</li>
 *   <li>Bloqueos manuales de agenda ({@link ProviderTimeOff})</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class ProviderAvailableSlotsService {

    private static final DateTimeFormatter TIME_LABEL = DateTimeFormatter.ofPattern("HH:mm");

    private final ProviderProfileRepository providerProfileRepository;
    private final BookingRepository bookingRepository;
    private final ProviderTimeOffRepository providerTimeOffRepository;

    @Transactional(readOnly = true)
    public List<AvailableSlotResponse> getAvailableSlots(Long providerId, LocalDate date, int durationMinutes, Long ignoreBookingId) {
        ProviderProfile provider = providerProfileRepository.findById(providerId)
                .orElseThrow(() -> new ResourceNotFoundException("Prestador no encontrado"));

        if (!isWorkingDay(provider.getServiceDays(), date.getDayOfWeek())) {
            return List.of();
        }

        int safeDuration = Math.max(30, Math.min(durationMinutes, 480));
        int stepMinutes = safeDuration >= 60 ? 60 : 30;
        LocalTime[] hours = resolveWorkingHours(provider.getServiceHours());
        LocalDateTime dayStart = date.atTime(hours[0]);
        LocalDateTime dayEnd = date.atTime(hours[1]);
        LocalDateTime nowPlusBuffer = LocalDateTime.now().plusMinutes(15);

        List<Booking> activeBookings = bookingRepository.findByProvider_IdAndScheduledAtBetweenAndStatusNotInOrderByScheduledAtAsc(
                providerId,
                date.atStartOfDay().minusDays(1),
                date.plusDays(1).atStartOfDay(),
                BookingStatus.SLOT_RELEASED
        );
        List<ProviderTimeOff> timeOffs = providerTimeOffRepository
                .findByProvider_IdAndEndAtGreaterThanEqualAndStartAtLessThanEqualOrderByStartAtAsc(
                        providerId,
                        date.atStartOfDay(),
                        date.plusDays(1).atStartOfDay()
                );

        List<AvailableSlotResponse> slots = new ArrayList<>();
        LocalDateTime cursor = dayStart;
        while (!cursor.plusMinutes(safeDuration).isAfter(dayEnd)) {
            LocalDateTime slotEnd = cursor.plusMinutes(safeDuration);
            String label = cursor.format(TIME_LABEL);

            if (cursor.isBefore(nowPlusBuffer)) {
                slots.add(new AvailableSlotResponse(cursor, slotEnd, label, false, "Horario pasado"));
            } else {
                String conflict = findConflict(cursor, slotEnd, activeBookings, timeOffs, ignoreBookingId);
                slots.add(new AvailableSlotResponse(cursor, slotEnd, label, conflict == null, conflict));
            }
            cursor = cursor.plusMinutes(stepMinutes);
        }
        return slots;
    }

    public static boolean isWorkingDay(ServiceDays serviceDays, DayOfWeek dayOfWeek) {
        if (serviceDays == null || serviceDays == ServiceDays.LUN_DOM) {
            return true;
        }
        return switch (serviceDays) {
            case LUN_VIE -> dayOfWeek != DayOfWeek.SATURDAY && dayOfWeek != DayOfWeek.SUNDAY;
            case LUN_SAB -> dayOfWeek != DayOfWeek.SUNDAY;
            case SAB_DOM -> dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY;
            case LUN_DOM -> true;
        };
    }

    public static LocalTime[] resolveWorkingHours(ServiceHours serviceHours) {
        if (serviceHours == null) {
            return new LocalTime[]{LocalTime.of(9, 0), LocalTime.of(19, 0)};
        }
        return switch (serviceHours) {
            case H08_17 -> new LocalTime[]{LocalTime.of(8, 0), LocalTime.of(17, 0)};
            case H09_18 -> new LocalTime[]{LocalTime.of(9, 0), LocalTime.of(18, 0)};
            case H08_20 -> new LocalTime[]{LocalTime.of(8, 0), LocalTime.of(20, 0)};
            case H24 -> new LocalTime[]{LocalTime.of(7, 0), LocalTime.of(22, 0)};
        };
    }

    private static String findConflict(LocalDateTime start, LocalDateTime end,
                                       List<Booking> bookings, List<ProviderTimeOff> timeOffs,
                                       Long ignoreBookingId) {
        if (bookings != null) {
            for (Booking b : bookings) {
                if (ignoreBookingId != null && ignoreBookingId.equals(b.getId())) continue;
                if (b.getScheduledAt() == null) continue;
                LocalDateTime bStart = b.getScheduledAt();
                LocalDateTime bEnd = b.getScheduledEndAt() != null ? b.getScheduledEndAt() : bStart.plusMinutes(120);
                if (bStart.isBefore(end) && bEnd.isAfter(start)) {
                    return "Ocupado";
                }
            }
        }
        if (timeOffs != null) {
            for (ProviderTimeOff off : timeOffs) {
                if (off.getStartAt() != null && off.getEndAt() != null
                        && off.getStartAt().isBefore(end) && off.getEndAt().isAfter(start)) {
                    return off.getReason() != null && !off.getReason().isBlank() ? off.getReason() : "No disponible";
                }
            }
        }
        return null;
    }
}
