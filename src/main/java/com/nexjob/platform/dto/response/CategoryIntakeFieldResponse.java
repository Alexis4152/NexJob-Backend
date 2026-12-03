package com.nexjob.platform.dto.response;

import com.nexjob.platform.enums.IntakeFieldType;
import lombok.Builder;

import java.util.List;

@Builder
public record CategoryIntakeFieldResponse(
        String id,
        String label,
        IntakeFieldType type,
        List<String> options,
        String showIfChecked,
        String showIfFieldId,
        String showIfValue,
        String unit
) {}
