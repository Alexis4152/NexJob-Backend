package com.nexjob.platform.dto.response;

import lombok.Builder;

import java.time.LocalDate;

@Builder
public record DailyVisitsPoint(
        LocalDate date,
        long visits,
        long uniqueVisitors
) {}
