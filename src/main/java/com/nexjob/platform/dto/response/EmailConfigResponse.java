package com.nexjob.platform.dto.response;

import lombok.Builder;

@Builder
public record EmailConfigResponse(
        Boolean enabled,
        String smtpHost,
        Integer smtpPort,
        String smtpUsername,
        String fromAddress
) {}
