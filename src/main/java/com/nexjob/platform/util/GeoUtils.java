package com.nexjob.platform.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Calculo de distancia entre dos coordenadas (formula de Haversine) y pre-filtrado de caja
 * delimitadora (Bounding Box) para aprovechar indices B-Tree sobre (latitude, longitude) en SQL.
 */
public final class GeoUtils {

    private static final double EARTH_RADIUS_KM = 6371.0;

    private GeoUtils() {
    }

    public record BoundingBox(BigDecimal minLat, BigDecimal maxLat, BigDecimal minLng, BigDecimal maxLng) {
    }

    public static double distanceKm(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_KM * c;
    }

    /**
     * Calcula una caja rectangular aproximada alrededor de (lat, lng) con un margen de seguridad
     * para pre-filtrar en base de datos antes del calculo exacto de Haversine.
     */
    public static BoundingBox boundingBox(double lat, double lng, double radiusKm) {
        double safeRadiusKm = Math.max(0.1, radiusKm) * 1.05; // 5% de margen por curvatura
        double latDelta = Math.toDegrees(safeRadiusKm / EARTH_RADIUS_KM);
        double cosLat = Math.max(0.01, Math.cos(Math.toRadians(lat)));
        double lngDelta = Math.toDegrees(safeRadiusKm / (EARTH_RADIUS_KM * cosLat));

        double minLat = Math.max(-90.0, lat - latDelta);
        double maxLat = Math.min(90.0, lat + latDelta);
        double minLng = Math.max(-180.0, lng - lngDelta);
        double maxLng = Math.min(180.0, lng + lngDelta);

        return new BoundingBox(
                BigDecimal.valueOf(minLat).setScale(6, RoundingMode.FLOOR),
                BigDecimal.valueOf(maxLat).setScale(6, RoundingMode.CEILING),
                BigDecimal.valueOf(minLng).setScale(6, RoundingMode.FLOOR),
                BigDecimal.valueOf(maxLng).setScale(6, RoundingMode.CEILING)
        );
    }
}
