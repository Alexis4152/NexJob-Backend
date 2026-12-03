package com.nexjob.platform.repository;

import com.nexjob.platform.entity.ServiceOffering;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ServiceOfferingRepository extends JpaRepository<ServiceOffering, Long> {

    @EntityGraph(attributePaths = {"provider", "category"})
    List<ServiceOffering> findByProvider_IdAndIsActiveTrue(Long providerId);

    @EntityGraph(attributePaths = {"provider", "category"})
    List<ServiceOffering> findByProvider_IdAndCategory_IdAndIsActiveTrue(Long providerId, Long categoryId);

    @EntityGraph(attributePaths = {"provider", "category"})
    Page<ServiceOffering> findByProvider_Id(Long providerId, Pageable pageable);

    @EntityGraph(attributePaths = {"provider", "category"})
    Optional<ServiceOffering> findByIdAndProvider_Id(Long id, Long providerId);

    @EntityGraph(attributePaths = {"provider", "category"})
    Optional<ServiceOffering> findByIdAndIsActiveTrue(Long id);

    // "Tipo especifico" del buscador: no hay tabla de subcategorias, asi que se ofrecen
    // los titulos de servicios reales que ya existen dentro de la categoria elegida.
    @Query("SELECT DISTINCT so.title FROM ServiceOffering so " +
           "WHERE so.category.id = :categoryId AND so.isActive = true ORDER BY so.title")
    List<String> findDistinctActiveTitlesByCategory(@Param("categoryId") Long categoryId);

    /**
     * Obtiene en una sola consulta el precio minimo de servicios activos por cada prestador
     * solicitado, evitando el problema N+1 en el listado/busqueda de prestadores.
     */
    @Query("SELECT so.provider.id, MIN(so.price) FROM ServiceOffering so " +
           "WHERE so.provider.id IN :providerIds AND so.isActive = true AND so.price > 0 " +
           "GROUP BY so.provider.id")
    List<Object[]> findMinActivePricesByProviderIds(@Param("providerIds") Collection<Long> providerIds);
}
