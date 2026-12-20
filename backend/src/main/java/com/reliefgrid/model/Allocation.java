package com.reliefgrid.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "allocations")
public class Allocation {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "allocation_run_id")
    private AllocationRun allocationRun;

    @ManyToOne(optional = false, fetch = FetchType.EAGER)
    @JoinColumn(name = "resource_request_id", nullable = false)
    private ResourceRequest resourceRequest;

    @ManyToOne(optional = false, fetch = FetchType.EAGER)
    @JoinColumn(name = "warehouse_id", nullable = false)
    private Warehouse warehouse;

    @ManyToOne(optional = false, fetch = FetchType.EAGER)
    @JoinColumn(name = "inventory_id", nullable = false)
    private Inventory inventory;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "priority_score", nullable = false)
    private double priorityScore;

    @Column(name = "distance_km")
    private Double distanceKm;

    @Column(name = "estimated_transit_hours")
    private Double estimatedTransitHours;

    @Column(name = "delivery_feasible", nullable = false)
    private boolean deliveryFeasible = true;

    @Column(columnDefinition = "TEXT")
    private String explanation;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private Enums.AllocationStatus status = Enums.AllocationStatus.RECOMMENDED;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "approved_by_user_id")
    private AppUser approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Version
    private Long version = 0L;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @PreUpdate
    void onUpdate() { this.updatedAt = Instant.now(); }

    public Long getId() { return id; }
    public AllocationRun getAllocationRun() { return allocationRun; }
    public void setAllocationRun(AllocationRun allocationRun) { this.allocationRun = allocationRun; }
    public ResourceRequest getResourceRequest() { return resourceRequest; }
    public void setResourceRequest(ResourceRequest resourceRequest) { this.resourceRequest = resourceRequest; }
    public Warehouse getWarehouse() { return warehouse; }
    public void setWarehouse(Warehouse warehouse) { this.warehouse = warehouse; }
    public Inventory getInventory() { return inventory; }
    public void setInventory(Inventory inventory) { this.inventory = inventory; }
    public int getQuantity() { return quantity; }
    public void setQuantity(int quantity) { this.quantity = quantity; }
    public double getPriorityScore() { return priorityScore; }
    public void setPriorityScore(double priorityScore) { this.priorityScore = priorityScore; }
    public Double getDistanceKm() { return distanceKm; }
    public void setDistanceKm(Double distanceKm) { this.distanceKm = distanceKm; }
    public Double getEstimatedTransitHours() { return estimatedTransitHours; }
    public void setEstimatedTransitHours(Double estimatedTransitHours) { this.estimatedTransitHours = estimatedTransitHours; }
    public boolean isDeliveryFeasible() { return deliveryFeasible; }
    public void setDeliveryFeasible(boolean deliveryFeasible) { this.deliveryFeasible = deliveryFeasible; }
    public String getExplanation() { return explanation; }
    public void setExplanation(String explanation) { this.explanation = explanation; }
    public Enums.AllocationStatus getStatus() { return status; }
    public void setStatus(Enums.AllocationStatus status) { this.status = status; }
    public AppUser getApprovedBy() { return approvedBy; }
    public void setApprovedBy(AppUser approvedBy) { this.approvedBy = approvedBy; }
    public Instant getApprovedAt() { return approvedAt; }
    public void setApprovedAt(Instant approvedAt) { this.approvedAt = approvedAt; }
    public Long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
