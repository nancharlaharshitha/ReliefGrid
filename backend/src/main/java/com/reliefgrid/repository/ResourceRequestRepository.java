package com.reliefgrid.repository;

import com.reliefgrid.model.Enums;
import com.reliefgrid.model.ResourceRequest;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface ResourceRequestRepository extends JpaRepository<ResourceRequest, Long> {
    List<ResourceRequest> findAllByOrderByCreatedAtDescIdDesc();
    long countByStatus(Enums.RequestStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM ResourceRequest r WHERE r.id = :id")
    Optional<ResourceRequest> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT COUNT(r) FROM ResourceRequest r WHERE r.urgency = :urgency " +
           "AND r.status <> com.reliefgrid.model.Enums$RequestStatus.REJECTED " +
           "AND (r.requiredQuantity - r.locallyAvailable - r.fulfilledQuantity) > 0")
    long countOpenShortagesByUrgency(@Param("urgency") Enums.Severity urgency);
}
