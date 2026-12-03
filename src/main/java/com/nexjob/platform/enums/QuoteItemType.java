package com.nexjob.platform.enums;

/**
 * Clasificacion de cada linea dentro de una cotizacion detallada ({@code BookingQuoteItem}):
 * permite distinguir materiales y mano de obra incluidos en el total a pagar respecto de
 * aquellos materiales sugeridos que el cliente comprara por su cuenta ("Solo mano de obra").
 */
public enum QuoteItemType {
    MANO_DE_OBRA,
    MATERIAL,
    HERRAMIENTA,
    MATERIAL_CLIENTE_APORTA;

    public boolean isIncludedInTotal() {
        return this != MATERIAL_CLIENTE_APORTA;
    }
}
