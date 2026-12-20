package com.reliefgrid.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.time.Instant;

@Entity
@Table(name = "resource_requests")
public class ResourceRequest {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.EAGER)
    @JoinColumn(name = "emergency_id", nullable = false)
    private Emergency emergency;

    @NotBlank @Column(name = "resource_type", nullable = false, length = 120)
    private String resourceType;

    @Column(name = "resource_type_key", nullable = false, length = 120)
    private String resourceTypeKey;

    @Min(1) @Column(name = "required_quantity", nullable = false)
    private int requiredQuantity;

    @Min(0) @Column(name = "locally_available", nullable = false)
    private int locallyAvailable;

    @Min(0) @Column(name = "fulfilled_quantity", nullable = false)
    private int fulfilledQuantity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private Enums.Severity urgency;

    @Min(1) @Column(name = "hours_to_deadline", nullable = false)
    private int hoursToDeadline = 24;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private Enums.RequestStatus status = Enums.RequestStatus.PENDING;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "requested_by_user_id")
    private AppUser requestedBy;

    @Version
    private Long version = 0L;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @PrePersist @PreUpdate
    void syncAndTouch() {
        this.resourceType = this.resourceType == null ? "" : this.resourceType.trim();
        this.resourceTypeKey = Inventory.normalizeKey(this.resourceType);
        this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public Emergency getEmergency() { return emergency; }
    public void setEmergency(Emergency emergency) { this.emergency = emergency; }
    public String getResourceType() { return resourceType; }
    public void setResourceType(String resourceType) {
        this.resourceType = resourceType == null ? "" : resourceType.trim();
        this.resourceTypeKey = Inventory.normalizeKey(this.resourceType);
    }
    public String getResourceTypeKey() { return resourceTypeKey; }
    public int getRequiredQuantity() { return requiredQuantity; }
    public void setRequiredQuantity(int requiredQuantity) { this.requiredQuantity = requiredQuantity; }
    public int getLocallyAvailable() { return locallyAvailable; }
    public void setLocallyAvailable(int locallyAvailable) { this.locallyAvailable = locallyAvailable; }
    public int getFulfilledQuantity() { return fulfilledQuantity; }
    public void setFulfilledQuantity(int fulfilledQuantity) { this.fulfilledQuantity = fulfilledQuantity; }
    public Enums.Severity getUrgency() { return urgency; }
    public void setUrgency(Enums.Severity urgency) { this.urgency = urgency; }
    public int getHoursToDeadline() { return hoursToDeadline; }
    public void setHoursToDeadline(int hoursToDeadline) { this.hoursToDeadline = hoursToDeadline; }
    public Enums.RequestStatus getStatus() { return status; }
    public void setStatus(Enums.RequestStatus status) { this.status = status; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public AppUser getRequestedBy() { return requestedBy; }
    public void setRequestedBy(AppUser requestedBy) { this.requestedBy = requestedBy; }
    public Long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    /** Total external gap before approved/fulfilled allocations. */
    public int getGrossShortage() { return Math.max(0, requiredQuantity - locallyAvailable); }

    /** Remaining unmet shortage after subtracting already committed/fulfilled quantity. */
    public int getShortage() { return Math.max(0, requiredQuantity - locallyAvailable - fulfilledQuantity); }
}
