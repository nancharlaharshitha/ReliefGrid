package com.reliefgrid.repository;

import com.reliefgrid.model.Enums;
import com.reliefgrid.model.Shipment;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface ShipmentRepository extends JpaRepository<Shipment, Long> {
    boolean existsByAllocationId(Long allocationId);
    Optional<Shipment> findByAllocationId(Long allocationId);
    List<Shipment> findAllByOrderByCreatedAtDescIdDesc();
    long countByStatusNot(Enums.ShipmentStatus status);
    long countByStatus(Enums.ShipmentStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Shipment s WHERE s.id = :id")
    Optional<Shipment> findByIdForUpdate(@Param("id") Long id);
}
