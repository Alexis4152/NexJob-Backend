package com.nexjob.platform.mapper;

import com.nexjob.platform.dto.response.SupportTicketResponse;
import com.nexjob.platform.entity.SupportTicket;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface SupportTicketMapper {
    @Mapping(target = "bookingId", source = "booking.id")
    @Mapping(target = "bookingFolio", source = "booking.folio")
    SupportTicketResponse toResponse(SupportTicket t);
}
