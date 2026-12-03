package com.nexjob.platform.mapper;

import com.nexjob.platform.dto.response.ReviewResponse;
import com.nexjob.platform.entity.Review;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface ReviewMapper {
    @Mapping(target = "bookingId", source = "booking.id")
    @Mapping(target = "serviceId", source = "booking.service.id")
    @Mapping(target = "serviceTitle", source = "booking.service.title")
    @Mapping(target = "clientFirstName", source = "client.firstName")
    @Mapping(target = "clientLastName", source = "client.lastName")
    ReviewResponse toResponse(Review r);
}
