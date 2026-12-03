package com.nexjob.platform.mapper;

import com.nexjob.platform.dto.response.PlatformConfigResponse;
import com.nexjob.platform.entity.PlatformConfig;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface PlatformConfigMapper {
    PlatformConfigResponse toResponse(PlatformConfig c);
}
