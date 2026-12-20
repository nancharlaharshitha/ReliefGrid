package com.reliefgrid.model;

public final class Enums {
    private Enums() {}

    public enum Role { NGO, WAREHOUSE_MANAGER, COORDINATOR }
    public enum Severity { CRITICAL, HIGH, MEDIUM, LOW }
    public enum EmergencyStatus { ACTIVE, CONTAINED, RESOLVED, CLOSED }
    public enum RequestStatus { PENDING, APPROVED, REJECTED, PARTIALLY_FULFILLED, FULFILLED }
    public enum AllocationStatus { RECOMMENDED, APPROVED, REJECTED, CANCELLED }
    public enum ShipmentStatus { READY_FOR_DISPATCH, DISPATCHED, IN_TRANSIT, DELIVERED }
    public enum AttachmentEntityType { EMERGENCY, SHIPMENT }
    public enum OutboxStatus { PENDING, PUBLISHED, FAILED }
}
