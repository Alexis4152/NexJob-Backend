package com.nexjob.platform.dto.response;

import java.math.BigDecimal;
import java.util.List;

/**
 * Informacion geografica y opciones de ciudad/municipio/colonias asociadas a un
 * Codigo Postal mexicano (catalogo SEPOMEX/GeoNames en {@code postal_codes}).
 */
public record PostalCodeInfoResponse(
        String postalCode,
        String state,
        String municipality,
        List<String> cities,
        List<String> neighborhoods,
        BigDecimal latitude,
        BigDecimal longitude
) {
}
