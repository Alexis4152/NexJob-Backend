package com.nexjob.platform.dto.response;

import lombok.Builder;

@Builder
public record TopPathResponse(
        String path,
        long visits
) {}
