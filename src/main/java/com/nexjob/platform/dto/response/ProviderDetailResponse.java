package com.nexjob.platform.dto.response;

import com.nexjob.platform.enums.ServiceDays;
import com.nexjob.platform.enums.ServiceHours;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

/** Perfil publico completo de un prestador: datos, categorias, servicios activos, portafolio verificado y resenas. */
@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class ProviderDetailResponse {
    private Long id;
    private String businessName;
    private String bio;
    private Integer yearsExperience;
    private String city;
    private String profileImageUrl;
    private ServiceDays serviceDays;
    private ServiceHours serviceHours;
    private BigDecimal averageRating;
    private Integer totalReviews;
    private Boolean isVerified;
    private Boolean emailVerified;
    private Boolean phoneVerified;
    private Boolean profileComplete;
    private Integer completedJobs;
    /** Promedio real (ultimas 5 solicitudes aceptadas/rechazadas) en minutos; null si aun no tiene historial. */
    private Long averageResponseMinutes;
    /** "BASICO" | "VERIFICADO" | "DESTACADO" | null (ni siquiera cumple el nivel basico). */
    private String trustTier;
    private List<CategoryResponse> categories;
    private List<ServiceOfferingResponse> services;
    private List<ReviewResponse> recentReviews;
    /** Evidencias fotograficas reales de contrataciones aprobadas (APROBADO) en NexJob. */
    private List<VerifiedPortfolioItemResponse> verifiedPortfolio;
}
