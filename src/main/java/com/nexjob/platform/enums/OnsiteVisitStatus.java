package com.nexjob.platform.enums;

/**
 * Estado del acuerdo para una visita previa de levantamiento/evaluacion en sitio antes de emitir
 * la cotizacion formal en servicios {@link PriceType#COTIZACION}.
 */
public enum OnsiteVisitStatus {
    NINGUNA,
    PENDIENTE_CLIENTE,
    PENDIENTE_PRESTADOR,
    CONFIRMADA,
    RECHAZADA
}
