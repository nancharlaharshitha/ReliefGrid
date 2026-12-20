package com.reliefgrid.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.time.Instant;

@Entity
@Table(name = "emergencies")
public class Emergency {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank @Column(nullable = false, length = 160)
    private String name;

    @NotBlank @Column(nullable = false, length = 200)
    private String location;

    @NotBlank @Column(name = "emergency_type", nullable = false, length = 80)
    private String emergencyType;

    @Min(1) @Column(name = "affected_population", nullable = false)
    private int affectedPopulation;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private Enums.Severity severity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private Enums.EmergencyStatus status = Enums.EmergencyStatus.ACTIVE;

    private Double latitude;
    private Double longitude;

    @Column(columnDefinition = "TEXT")
    private String description;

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
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public String getEmergencyType() { return emergencyType; }
    public void setEmergencyType(String emergencyType) { this.emergencyType = emergencyType; }
    public int getAffectedPopulation() { return affectedPopulation; }
    public void setAffectedPopulation(int affectedPopulation) { this.affectedPopulation = affectedPopulation; }
    public Enums.Severity getSeverity() { return severity; }
    public void setSeverity(Enums.Severity severity) { this.severity = severity; }
    public Enums.EmergencyStatus getStatus() { return status; }
    public void setStatus(Enums.EmergencyStatus status) { this.status = status; }
    public Double getLatitude() { return latitude; }
    public void setLatitude(Double latitude) { this.latitude = latitude; }
    public Double getLongitude() { return longitude; }
    public void setLongitude(Double longitude) { this.longitude = longitude; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public AppUser getCreatedBy() { return createdBy; }
    public void setCreatedBy(AppUser createdBy) { this.createdBy = createdBy; }
    public Long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
