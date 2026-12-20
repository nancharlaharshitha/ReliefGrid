package com.reliefgrid.repository;

import com.reliefgrid.model.Allocation;
import com.reliefgrid.model.Enums;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface AllocationRepository extends JpaRepository<Allocation, Long> {
    List<Allocation> findAllByOrderByCreatedAtDescIdDesc();
    List<Allocation> findByStatusOrderByPriorityScoreDescIdAsc(Enums.AllocationStatus status);
    List<Allocation> findByResourceRequestId(Long requestId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Allocation a WHERE a.id = :id")
    Optional<Allocation> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT COALESCE(SUM(a.quantity), 0) FROM Allocation a WHERE a.resourceRequest.id = :requestId AND a.status = :status")
    int sumQuantityByRequestIdAndStatus(@Param("requestId") Long requestId, @Param("status") Enums.AllocationStatus status);

    void deleteByStatus(Enums.AllocationStatus status);
}
