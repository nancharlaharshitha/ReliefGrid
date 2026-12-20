package com.reliefgrid.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.Min;
import java.time.Instant;
import java.util.Locale;

@Entity
@Table(name = "inventory", uniqueConstraints = @UniqueConstraint(name = "uq_inventory_wh_resource", columnNames = {"warehouse_id", "resource_type_key"}))
public class Inventory {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.EAGER)
    @JoinColumn(name = "warehouse_id", nullable = false)
    private Warehouse warehouse;

    @Column(name = "resource_type", nullable = false, length = 120)
    private String resourceType;

    @Column(name = "resource_type_key", nullable = false, length = 120)
    private String resourceTypeKey;

    @Min(0) @Column(name = "total_quantity", nullable = false)
    private int totalQuantity;

    @Min(0) @Column(name = "reserved_quantity", nullable = false)
    private int reservedQuantity;

    @Min(0) @Column(name = "dispatched_quantity", nullable = false)
    private int dispatchedQuantity;

    @Min(0) @Column(name = "damaged_quantity", nullable = false)
    private int damagedQuantity;

    @Version
    private Long version = 0L;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public static String normalizeKey(String resourceType) {
        return resourceType == null ? "" : resourceType.trim().toLowerCase(Locale.ROOT);
    }

    @PrePersist @PreUpdate
    void syncAndTouch() {
        this.resourceType = this.resourceType == null ? "" : this.resourceType.trim();
        this.resourceTypeKey = normalizeKey(this.resourceType);
        this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public Warehouse getWarehouse() { return warehouse; }
    public void setWarehouse(Warehouse warehouse) { this.warehouse = warehouse; }
    public String getResourceType() { return resourceType; }
    public void setResourceType(String resourceType) {
        this.resourceType = resourceType == null ? "" : resourceType.trim();
        this.resourceTypeKey = normalizeKey(this.resourceType);
    }
    public String getResourceTypeKey() { return resourceTypeKey; }
    public int getTotalQuantity() { return totalQuantity; }
    public void setTotalQuantity(int totalQuantity) { this.totalQuantity = totalQuantity; }
    public int getReservedQuantity() { return reservedQuantity; }
    public void setReservedQuantity(int reservedQuantity) { this.reservedQuantity = reservedQuantity; }
    public int getDispatchedQuantity() { return dispatchedQuantity; }
    public void setDispatchedQuantity(int dispatchedQuantity) { this.dispatchedQuantity = dispatchedQuantity; }
    public int getDamagedQuantity() { return damagedQuantity; }
    public void setDamagedQuantity(int damagedQuantity) { this.damagedQuantity = damagedQuantity; }
    public Long getVersion() { return version; }
    public Instant getUpdatedAt() { return updatedAt; }

    public int getAvailableQuantity() {
        return Math.max(0, totalQuantity - reservedQuantity - dispatchedQuantity - damagedQuantity);
    }
}
