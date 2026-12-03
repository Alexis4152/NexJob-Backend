package com.nexjob.platform.mapper;

import com.nexjob.platform.dto.response.NotificationResponse;
import com.nexjob.platform.entity.Notification;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface NotificationMapper {
    NotificationResponse toResponse(Notification n);
}
