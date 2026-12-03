package com.nexjob.platform.dto.response;

import lombok.Builder;

import java.util.List;

@Builder
public record CategoryResponse(
        Long id,
        String name,
        String slug,
        String description,
        String icon,
        List<CategoryIntakeFieldResponse> intakeFields
) {}
