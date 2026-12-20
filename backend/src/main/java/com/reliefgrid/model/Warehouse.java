package com.reliefgrid.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.time.Instant;

@Entity
@Table(name = "warehouses")
public class Warehouse {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank @Column(nullable = false, length = 160)
    private String name;

    @NotBlank @Column(nullable = false, length = 200)
    private String location;

    private Double latitude;
    private Double longitude;

    @Min(1) @Column(name = "dispatch_capacity_per_run", nullable = false)
    private int dispatchCapacityPerRun = 10000;

    @Min(1) @Column(name = "transport_capacity_per_run", nullable = false)
    private int transportCapacityPerRun = 5000;

    @Column(name = "max_delivery_distance_km", nullable = false)
    private double maxDeliveryDistanceKm = 500.0;

    @Column(name = "avg_speed_kmh", nullable = false)
    private double avgSpeedKmh = 45.0;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "managed_by_user_id")
    private AppUser managedBy;

    @Version
    private Long version = 0L;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @PreUpdate
    void onUpdate() { this.updatedAt = Instant.now(); }

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public Double getLatitude() { return latitude; }
    public void setLatitude(Double latitude) { this.latitude = latitude; }
    public Double getLongitude() { return longitude; }
    public void setLongitude(Double longitude) { this.longitude = longitude; }
    public int getDispatchCapacityPerRun() { return dispatchCapacityPerRun; }
    public void setDispatchCapacityPerRun(int dispatchCapacityPerRun) { this.dispatchCapacityPerRun = dispatchCapacityPerRun; }
    public int getTransportCapacityPerRun() { return transportCapacityPerRun; }
    public void setTransportCapacityPerRun(int transportCapacityPerRun) { this.transportCapacityPerRun = transportCapacityPerRun; }
    public double getMaxDeliveryDistanceKm() { return maxDeliveryDistanceKm; }
    public void setMaxDeliveryDistanceKm(double maxDeliveryDistanceKm) { this.maxDeliveryDistanceKm = maxDeliveryDistanceKm; }
    public double getAvgSpeedKmh() { return avgSpeedKmh; }
    public void setAvgSpeedKmh(double avgSpeedKmh) { this.avgSpeedKmh = avgSpeedKmh; }
    public AppUser getManagedBy() { return managedBy; }
    public void setManagedBy(AppUser managedBy) { this.managedBy = managedBy; }
    public Long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
