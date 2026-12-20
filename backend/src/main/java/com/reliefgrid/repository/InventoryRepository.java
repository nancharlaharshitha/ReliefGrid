package com.reliefgrid.repository;

import com.reliefgrid.model.Enums;
import com.reliefgrid.model.Inventory;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface InventoryRepository extends JpaRepository<Inventory, Long> {
    List<Inventory> findByResourceTypeKeyOrderByIdAsc(String resourceTypeKey);
    List<Inventory> findByResourceTypeIgnoreCase(String resourceType);
    Optional<Inventory> findByWarehouseIdAndResourceTypeKey(Long warehouseId, String resourceTypeKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Inventory i WHERE i.id = :id")
    Optional<Inventory> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Inventory i WHERE i.warehouse.id = :warehouseId AND i.resourceTypeKey = :key")
    Optional<Inventory> findByWarehouseAndKeyForUpdate(@Param("warehouseId") Long warehouseId, @Param("key") String key);

    @Query("SELECT COALESCE(SUM(CASE WHEN (i.totalQuantity - i.reservedQuantity - i.dispatchedQuantity - i.damagedQuantity) > 0 " +
           "THEN (i.totalQuantity - i.reservedQuantity - i.dispatchedQuantity - i.damagedQuantity) ELSE 0 END), 0) FROM Inventory i")
    long sumAvailableUnits();

    List<Inventory> findByWarehouseIdOrderByResourceTypeAsc(Long warehouseId);
}
