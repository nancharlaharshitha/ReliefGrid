package com.reliefgrid.dto;

import com.reliefgrid.model.Enums;
import jakarta.validation.constraints.*;

public final class Requests {
    private Requests() {}

    public record EmergencyCreate(
        @NotBlank @Size(max = 160) String name,
        @NotBlank @Size(max = 200) String location,
        @NotBlank @Size(max = 80) String emergencyType,
        @Min(1) int affectedPopulation,
        @NotNull Enums.Severity severity,
        @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
        @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude,
        @Size(max = 2000) String description
    ) {}

    public record EmergencyStatusUpdate(
        @NotNull Enums.EmergencyStatus status
    ) {}

    public record ResourceRequestCreate(
        @NotNull Long emergencyId,
        @NotBlank @Size(max = 120) String resourceType,
        @Min(1) int requiredQuantity,
        @Min(0) int locallyAvailable,
        Enums.Severity urgency,
        @Min(1) @Max(720) int hoursToDeadline,
        @Size(max = 1000) String notes
    ) {}

    public record RequestStatusUpdate(
        @NotNull Enums.RequestStatus status
    ) {}

    public record WarehouseCreate(
        @NotBlank @Size(max = 160) String name,
        @NotBlank @Size(max = 200) String location,
        @Min(1) int dispatchCapacityPerRun,
        @Min(1) Integer transportCapacityPerRun,
        @DecimalMin("1.0") Double maxDeliveryDistanceKm,
        @DecimalMin("5.0") Double avgSpeedKmh,
        @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
        @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude
    ) {}

    public record InventoryCreate(
        @NotNull Long warehouseId,
        @NotBlank @Size(max = 120) String resourceType,
        @Min(0) int totalQuantity
    ) {}

    public record InventoryAdjust(
        @Min(0) int damagedDelta,
        @Min(0) int restockDelta
    ) {}

    public record ShipmentCreate(
        @NotNull Long allocationId,
        @Size(max = 80) String vehicleRef,
        @Size(max = 120) String driverName,
        @Size(max = 1000) String deliveryNotes
    ) {}

    public record ShipmentStatusUpdate(
        @NotNull Enums.ShipmentStatus status,
        @Size(max = 1000) String deliveryNotes
    ) {}
}
