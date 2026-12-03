package com.nexjob.platform.repository;

import com.nexjob.platform.entity.ProviderProfile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.lang.Nullable;

import java.util.Optional;

public interface ProviderProfileRepository extends JpaRepository<ProviderProfile, Long>, JpaSpecificationExecutor<ProviderProfile> {

    @Override
    @EntityGraph(attributePaths = {"user"})
    Page<ProviderProfile> findAll(@Nullable Specification<ProviderProfile> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"categories", "user"})
    Optional<ProviderProfile> findByUser_Id(Long userId);

    @EntityGraph(attributePaths = {"categories", "user"})
    Optional<ProviderProfile> findByIdAndIsActiveTrue(Long id);

    /**
     * Recalcula atomicamente en base de datos el promedio de calificacion y total de resenas
     * del prestador para evitar condiciones de carrera (lost updates) cuando concurren multiples resenas.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE provider_profiles
            SET average_rating = COALESCE((SELECT ROUND(CAST(AVG(rating) AS numeric), 2) FROM reviews WHERE provider_profile_id = :providerId), 0),
                total_reviews  = (SELECT COUNT(*) FROM reviews WHERE provider_profile_id = :providerId),
                version        = version + 1
            WHERE id = :providerId
            """, nativeQuery = true)
    void refreshRatingStats(@Param("providerId") Long providerId);
}
