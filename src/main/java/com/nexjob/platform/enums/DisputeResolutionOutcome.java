package com.nexjob.platform.enums;

/**
 * Dictamen emitido por el Administrador al mediar una contratacion en estado {@link BookingStatus#EN_DISPUTA}.
 */
public enum DisputeResolutionOutcome {
    /** El trabajo cumple lo acordado: la contratacion pasa a APROBADO y se libera el 100% del pago al prestador. */
    FAVOR_PRESTADOR,
    /** El reclamo del cliente procede totalmente: la contratacion pasa a CANCELADO sin cargo para el cliente. */
    FAVOR_CLIENTE,
    /** Acuerdo intermedio: se ajusta el monto acordado al valor dictaminado, pasa a APROBADO y se libera el pago ajustado. */
    ACUERDO_PARCIAL
}
