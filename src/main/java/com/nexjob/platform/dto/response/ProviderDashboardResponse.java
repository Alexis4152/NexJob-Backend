package com.nexjob.platform.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

/** Conteos del tablero Kanban y monedero financiero del prestador (en custodia, comision y neto liberado). */
@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class ProviderDashboardResponse {
    private long solicitados;
    private long porHacer;
    private long enProceso;
    private long concluidos;
    private List<BookingSummaryResponse> proximasVisitas;

    // ── Monedero del Prestador (Fase 1: Finanzas, Comisiones y Custodia) ──
    private BigDecimal escrowAmount;
    private BigDecimal grossReleasedAmount;
    private BigDecimal totalCommissionAmount;
    private BigDecimal netEarningsAmount;
    private BigDecimal commissionPercent;
}
