package com.nexjob.platform.dto.response;

import lombok.Builder;

@Builder
public record ServiceImageResponse(
        Long id,
        String url,
        Integer sortOrder
) {}
