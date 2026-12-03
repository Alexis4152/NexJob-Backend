package com.nexjob.platform.mapper;

import com.nexjob.platform.dto.response.EmailConfigResponse;
import com.nexjob.platform.entity.EmailConfig;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface EmailConfigMapper {
    EmailConfigResponse toResponse(EmailConfig c);
}
