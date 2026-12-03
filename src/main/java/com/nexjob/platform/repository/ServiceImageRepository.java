package com.nexjob.platform.repository;

import com.nexjob.platform.entity.ServiceImage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Set;

public interface ServiceImageRepository extends JpaRepository<ServiceImage, Long> {
    List<ServiceImage> findByService_IdOrderBySortOrderAsc(Long serviceId);
    List<ServiceImage> findByService_IdInOrderBySortOrderAsc(Collection<Long> serviceIds);
    void deleteByIdAndService_Id(Long id, Long serviceId);
    boolean existsByService_Provider_IdAndService_IsActiveTrue(Long providerId);

    @Query("SELECT DISTINCT si.service.provider.id FROM ServiceImage si " +
           "WHERE si.service.provider.id IN :providerIds AND si.service.isActive = true")
    Set<Long> findProviderIdsWithActiveServicePhotos(@Param("providerIds") Collection<Long> providerIds);
}
