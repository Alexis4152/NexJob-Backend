package com.nexjob.platform.service;

import com.nexjob.platform.dto.response.PostalCodeInfoResponse;
import com.nexjob.platform.entity.PostalCode;
import com.nexjob.platform.repository.PostalCodeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Traduce un codigo postal mexicano a una coordenada aproximada y devuelve las ciudades,
 * alcaldias/municipios y colonias asociadas usando el catalogo cargado en db/06_postal_codes.sql.
 * Un mismo CP suele cubrir varias colonias con centroides ligeramente distintos; se promedian
 * para obtener un centroide representativo del codigo postal.
 */
@Service
@RequiredArgsConstructor
public class PostalCodeLookupService {

    private final PostalCodeRepository postalCodeRepository;

    public record Coordinates(BigDecimal latitude, BigDecimal longitude) {
    }

    @Transactional(readOnly = true)
    public Optional<Coordinates> lookup(String postalCode) {
        return lookupDetails(postalCode)
                .filter(info -> info.latitude() != null && info.longitude() != null)
                .map(info -> new Coordinates(info.latitude(), info.longitude()));
    }

    @Transactional(readOnly = true)
    public Optional<PostalCodeInfoResponse> lookupDetails(String postalCode) {
        if (postalCode == null || postalCode.isBlank()) {
            return Optional.empty();
        }
        String cleanCode = postalCode.trim();
        List<PostalCode> matches = postalCodeRepository.findByPostalCode(cleanCode);
        if (matches.isEmpty()) {
            return Optional.empty();
        }

        BigDecimal latSum = BigDecimal.ZERO;
        BigDecimal lngSum = BigDecimal.ZERO;
        int coordCount = 0;

        String state = null;
        String municipality = null;
        Set<String> citiesSet = new LinkedHashSet<>();
        Set<String> neighborhoodsSet = new LinkedHashSet<>();

        for (PostalCode match : matches) {
            if (match.getLatitude() != null && match.getLongitude() != null) {
                latSum = latSum.add(match.getLatitude());
                lngSum = lngSum.add(match.getLongitude());
                coordCount++;
            }

            String rawState = normalizeState(trimToNull(match.getAdminName1()));
            String rawMuni = trimToNull(match.getAdminName2());
            String rawCity = trimToNull(match.getAdminName3());
            String rawPlace = trimToNull(match.getPlaceName());

            if (state == null && rawState != null) {
                state = rawState;
            }
            if (municipality == null && rawMuni != null) {
                municipality = rawMuni;
            }

            // 1. Ciudad / localidad oficial (admin_name3)
            if (rawCity != null) {
                citiesSet.add(rawCity);
            }
            // 2. Municipio / alcaldia (admin_name2)
            if (rawMuni != null) {
                citiesSet.add(rawMuni);
            }
            // 3. Combinacion descriptiva "Municipio, Ciudad/Estado" cuando son distintos
            if (rawMuni != null && rawCity != null && !rawMuni.equalsIgnoreCase(rawCity)) {
                citiesSet.add(rawMuni + ", " + rawCity);
            } else if (rawMuni != null && rawState != null && !rawMuni.equalsIgnoreCase(rawState)) {
                citiesSet.add(rawMuni + ", " + rawState);
            }

            // 4. Si no hubiera ni admin_name3 ni admin_name2, usar el estado como respaldo
            if (citiesSet.isEmpty() && rawState != null) {
                citiesSet.add(rawState);
            }

            if (rawPlace != null) {
                neighborhoodsSet.add(rawPlace);
            }
        }

        BigDecimal avgLat = null;
        BigDecimal avgLng = null;
        if (coordCount > 0) {
            BigDecimal divisor = BigDecimal.valueOf(coordCount);
            avgLat = latSum.divide(divisor, 6, RoundingMode.HALF_UP);
            avgLng = lngSum.divide(divisor, 6, RoundingMode.HALF_UP);
        }

        return Optional.of(new PostalCodeInfoResponse(
                cleanCode,
                state,
                municipality,
                new ArrayList<>(citiesSet),
                new ArrayList<>(neighborhoodsSet),
                avgLat,
                avgLng
        ));
    }

    private static String normalizeState(String state) {
        if (state == null) {
            return null;
        }
        if ("Distrito Federal".equalsIgnoreCase(state)) {
            return "Ciudad de México";
        }
        return state;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
