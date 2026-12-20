package com.reliefgrid.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "shipments", uniqueConstraints = {
    @UniqueConstraint(name = "uq_shipments_allocation", columnNames = "allocation_id"),
    @UniqueConstraint(name = "uq_shipments_tracking", columnNames = "tracking_code")
})
public class Shipment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(optional = false, fetch = FetchType.EAGER)
    @JoinColumn(name = "allocation_id", nullable = false, unique = true)
    private Allocation allocation;

    @Column(name = "tracking_code", nullable = false, unique = true, length = 64)
    private String trackingCode = "RG-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

    @Column(name = "vehicle_ref", length = 80)
    private String vehicleRef;

    @Column(name = "driver_name", length = 120)
    private String driverName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private Enums.ShipmentStatus status = Enums.ShipmentStatus.READY_FOR_DISPATCH;

    @Column(name = "dispatched_at")
    private Instant dispatchedAt;

    @Column(name = "in_transit_at")
    private Instant inTransitAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Column(name = "delivery_notes", columnDefinition = "TEXT")
    private String deliveryNotes;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "created_by_user_id")
    private AppUser createdBy;

    @Version
    private Long version = 0L;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @PreUpdate
    void onUpdate() { this.updatedAt = Instant.now(); }

    public Long getId() { return id; }
    public Allocation getAllocation() { return allocation; }
    public void setAllocation(Allocation allocation) { this.allocation = allocation; }
    public String getTrackingCode() { return trackingCode; }
    public void setTrackingCode(String trackingCode) { this.trackingCode = trackingCode; }
    public String getVehicleRef() { return vehicleRef; }
    public void setVehicleRef(String vehicleRef) { this.vehicleRef = vehicleRef; }
    public String getDriverName() { return driverName; }
    public void setDriverName(String driverName) { this.driverName = driverName; }
    public Enums.ShipmentStatus getStatus() { return status; }
    public void setStatus(Enums.ShipmentStatus status) { this.status = status; this.updatedAt = Instant.now(); }
    public Instant getDispatchedAt() { return dispatchedAt; }
    public void setDispatchedAt(Instant dispatchedAt) { this.dispatchedAt = dispatchedAt; }
    public Instant getInTransitAt() { return inTransitAt; }
    public void setInTransitAt(Instant inTransitAt) { this.inTransitAt = inTransitAt; }
    public Instant getDeliveredAt() { return deliveredAt; }
    public void setDeliveredAt(Instant deliveredAt) { this.deliveredAt = deliveredAt; }
    public String getDeliveryNotes() { return deliveryNotes; }
    public void setDeliveryNotes(String deliveryNotes) { this.deliveryNotes = deliveryNotes; }
    public AppUser getCreatedBy() { return createdBy; }
    public void setCreatedBy(AppUser createdBy) { this.createdBy = createdBy; }
    public Long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
