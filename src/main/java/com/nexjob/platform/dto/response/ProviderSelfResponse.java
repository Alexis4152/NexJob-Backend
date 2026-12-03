package com.nexjob.platform.dto.response;

import com.nexjob.platform.enums.KycStatus;
import com.nexjob.platform.enums.ServiceDays;
import com.nexjob.platform.enums.ServiceHours;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Perfil del prestador visto por el propio prestador y el administrador (incluye expediente KYC). */
@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class ProviderSelfResponse {
    private Long id;
    private String userFullName;
    private String userEmail;
    private String businessName;
    private String bio;
    private Integer yearsExperience;
    private String city;
    private String postalCode;
    private String profileImageUrl;
    private ServiceDays serviceDays;
    private ServiceHours serviceHours;
    private BigDecimal averageRating;
    private Integer totalReviews;
    private Boolean isVerified;
    private Boolean emailVerified;
    private Boolean phoneVerified;
    private Boolean profileComplete;
    private String curp;
    private String ineFrontUrl;
    private String ineBackUrl;
    private String addressProofUrl;
    private KycStatus kycStatus;
    private String kycRejectionReason;
    private LocalDateTime kycSubmittedAt;
    private LocalDateTime kycReviewedAt;
    private String clabe;
    private String bankName;
    private List<CategoryResponse> categories;
}
