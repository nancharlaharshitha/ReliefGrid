package com.reliefgrid.service;

import com.reliefgrid.aws.CloudWatchMetricsService;
import com.reliefgrid.aws.EventPublisherService;
import com.reliefgrid.dto.Requests;
import com.reliefgrid.model.*;
import com.reliefgrid.repository.*;
import com.reliefgrid.security.CurrentUserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.*;

@Service
public class ReliefGridService {
    private static final Logger log = LoggerFactory.getLogger(ReliefGridService.class);

    private static final Map<Enums.ShipmentStatus, Set<Enums.ShipmentStatus>> VALID_SHIPMENT_TRANSITIONS = Map.of(
        Enums.ShipmentStatus.READY_FOR_DISPATCH, Set.of(Enums.ShipmentStatus.DISPATCHED),
        Enums.ShipmentStatus.DISPATCHED, Set.of(Enums.ShipmentStatus.IN_TRANSIT),
        Enums.ShipmentStatus.IN_TRANSIT, Set.of(Enums.ShipmentStatus.DELIVERED),
        Enums.ShipmentStatus.DELIVERED, Set.of()
    );

    private final EmergencyRepository emergencies;
    private final ResourceRequestRepository requests;
    private final WarehouseRepository warehouses;
    private final InventoryRepository inventory;
    private final AllocationRepository allocations;
    private final AllocationRunRepository allocationRuns;
    private final ShipmentRepository shipments;
    private final EventOutboxRepository outboxRepo;
    private final CurrentUserService currentUser;
    private final AuditService auditService;
    private final EventPublisherService eventPublisher;
    private final CloudWatchMetricsService metricsService;

    public ReliefGridService(
        EmergencyRepository emergencies,
        ResourceRequestRepository requests,
        WarehouseRepository warehouses,
        InventoryRepository inventory,
        AllocationRepository allocations,
        AllocationRunRepository allocationRuns,
        ShipmentRepository shipments,
        EventOutboxRepository outboxRepo,
        CurrentUserService currentUser,
        AuditService auditService,
        EventPublisherService eventPublisher,
        CloudWatchMetricsService metricsService
    ) {
        this.emergencies = emergencies;
        this.requests = requests;
        this.warehouses = warehouses;
        this.inventory = inventory;
        this.allocations = allocations;
        this.allocationRuns = allocationRuns;
        this.shipments = shipments;
        this.outboxRepo = outboxRepo;
        this.currentUser = currentUser;
        this.auditService = auditService;
        this.eventPublisher = eventPublisher;
        this.metricsService = metricsService;
    }

    public List<Emergency> emergencies() {
        return emergencies.findAllByOrderByCreatedAtDescIdDesc();
    }

    @Transactional
    public Emergency createEmergency(Requests.EmergencyCreate d) {
        Emergency e = new Emergency();
        e.setName(d.name().trim());
        e.setLocation(d.location().trim());
        e.setEmergencyType(d.emergencyType().trim());
        e.setAffectedPopulation(d.affectedPopulation());
        e.setSeverity(d.severity());
        e.setLatitude(d.latitude());
        e.setLongitude(d.longitude());
        e.setDescription(d.description());
        e.setCreatedBy(currentUser.getOptional().orElse(null));
        Emergency saved = emergencies.save(e);

        auditService.record("EMERGENCY_CREATED", "Emergency", saved.getId(),
            saved.getName() + " (" + saved.getSeverity() + ", pop " + saved.getAffectedPopulation() + ")");
        if (saved.getSeverity() == Enums.Severity.CRITICAL) {
            eventPublisher.publishAlert(
                "ReliefGrid CRITICAL Emergency: " + saved.getName(),
                "CRITICAL_EMERGENCY_CREATED", "Emergency", String.valueOf(saved.getId()),
                Map.of("emergencyId", saved.getId(), "name", saved.getName(),
                    "location", saved.getLocation(), "affectedPopulation", saved.getAffectedPopulation()));
            metricsService.recordCount("CriticalEmergenciesCreated", 1);
        }
        return saved;
    }

    @Transactional
    public Emergency updateEmergencyStatus(Long id, Enums.EmergencyStatus status) {
        Emergency e = emergencies.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Emergency not found"));
        e.setStatus(status);
        Emergency saved = emergencies.save(e);
        auditService.record("EMERGENCY_STATUS_UPDATED", "Emergency", id, "Status -> " + status);
        return saved;
    }

    public List<ResourceRequest> requests() {
        return requests.findAllByOrderByCreatedAtDescIdDesc();
    }

    @Transactional
    public ResourceRequest createRequest(Requests.ResourceRequestCreate d) {
        Emergency e = emergencies.findById(d.emergencyId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Emergency not found"));
        if (d.locallyAvailable() > d.requiredQuantity()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Locally available quantity cannot exceed required quantity");
        }
        ResourceRequest r = new ResourceRequest();
        r.setEmergency(e);
        r.setResourceType(d.resourceType().trim());
        r.setRequiredQuantity(d.requiredQuantity());
        r.setLocallyAvailable(d.locallyAvailable());
        r.setUrgency(d.urgency() == null ? e.getSeverity() : d.urgency());
        r.setHoursToDeadline(d.hoursToDeadline());
        r.setNotes(d.notes());
        r.setRequestedBy(currentUser.getOptional().orElse(null));
        ResourceRequest saved = requests.save(r);

        auditService.record("REQUEST_CREATED", "ResourceRequest", saved.getId(),
            saved.getResourceType() + " shortage=" + saved.getShortage() + " urgency=" + saved.getUrgency());
        if (saved.getUrgency() == Enums.Severity.CRITICAL && saved.getShortage() > 0) {
            eventPublisher.publishAlert(
                "ReliefGrid Critical Shortage: " + saved.getResourceType(),
                "CRITICAL_REQUEST_CREATED", "ResourceRequest", String.valueOf(saved.getId()),
                Map.of("requestId", saved.getId(), "emergency", e.getName(),
                    "resourceType", saved.getResourceType(), "shortage", saved.getShortage()));
            metricsService.recordCount("CriticalRequestsCreated", 1);
        }
        return saved;
    }

    @Transactional
    public ResourceRequest updateRequestStatus(Long id, Enums.RequestStatus status) {
        ResourceRequest r = requests.findByIdForUpdate(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Resource request not found"));
        if (status == Enums.RequestStatus.REJECTED && r.getFulfilledQuantity() > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Cannot reject a request that already has approved allocations");
        }
        r.setStatus(status);
        ResourceRequest saved = requests.save(r);
        auditService.record("REQUEST_STATUS_UPDATED", "ResourceRequest", id, "Status -> " + status);
        return saved;
    }

    public List<Warehouse> warehouses() {
        return warehouses.findAllByOrderByNameAsc();
    }

    @Transactional
    public Warehouse createWarehouse(Requests.WarehouseCreate d) {
        Warehouse w = new Warehouse();
        w.setName(d.name().trim());
        w.setLocation(d.location().trim());
        w.setDispatchCapacityPerRun(d.dispatchCapacityPerRun());
        w.setTransportCapacityPerRun(d.transportCapacityPerRun() == null
            ? d.dispatchCapacityPerRun() : d.transportCapacityPerRun());
        w.setMaxDeliveryDistanceKm(d.maxDeliveryDistanceKm() == null ? 500.0 : d.maxDeliveryDistanceKm());
        w.setAvgSpeedKmh(d.avgSpeedKmh() == null ? 45.0 : d.avgSpeedKmh());
        w.setLatitude(d.latitude());
        w.setLongitude(d.longitude());
        w.setManagedBy(currentUser.getOptional().orElse(null));
        Warehouse saved = warehouses.save(w);

        auditService.record("WAREHOUSE_CREATED", "Warehouse", saved.getId(),
            saved.getName() + " dispatchCap=" + saved.getDispatchCapacityPerRun()
                + " transportCap=" + saved.getTransportCapacityPerRun());
        return saved;
    }

    public List<Inventory> inventory() {
        return inventory.findAll();
    }

    @Transactional
    public Inventory addInventory(Requests.InventoryCreate d) {
        Warehouse w = warehouses.findById(d.warehouseId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Warehouse not found"));
        String key = Inventory.normalizeKey(d.resourceType());
        Inventory i = inventory.findByWarehouseAndKeyForUpdate(w.getId(), key)
            .orElseGet(() -> {
                Inventory created = new Inventory();
                created.setWarehouse(w);
                created.setResourceType(d.resourceType().trim());
                return created;
            });
        i.setTotalQuantity(i.getTotalQuantity() + d.totalQuantity());
        try {
            Inventory saved = inventory.saveAndFlush(i);
            auditService.record("INVENTORY_ADDED", "Inventory", saved.getId(),
                w.getName() + " " + saved.getResourceType() + " +" + d.totalQuantity());
            return saved;
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Concurrent inventory update detected; please retry");
        }
    }

    @Transactional
    public Inventory adjustInventory(Long id, Requests.InventoryAdjust d) {
        Inventory i = inventory.findByIdForUpdate(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Inventory record not found"));
        int newTotal = i.getTotalQuantity() + d.restockDelta();
        int newDamaged = i.getDamagedQuantity() + d.damagedDelta();
        if (newDamaged + i.getReservedQuantity() + i.getDispatchedQuantity() > newTotal) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Damaged adjustment exceeds available unreserved stock");
        }
        i.setTotalQuantity(newTotal);
        i.setDamagedQuantity(newDamaged);
        Inventory saved = inventory.save(i);
        auditService.record("INVENTORY_ADJUSTED", "Inventory", id,
            "restock=+" + d.restockDelta() + " damaged=+" + d.damagedDelta());
        return saved;
    }

    public List<Allocation> allocations() {
        return allocations.findAllByOrderByCreatedAtDescIdDesc();
    }

    public List<AllocationRun> allocationRuns() {
        return allocationRuns.findTop20ByOrderByCreatedAtDescIdDesc();
    }

    /**
     * Atomically approves a recommended allocation using pessimistic row locks in a consistent order:
     * Allocation -> ResourceRequest -> Inventory (deadlock-free).
     */
    @Transactional
    public Allocation approve(Long id) {
        Allocation a = allocations.findByIdForUpdate(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Allocation not found"));
        if (a.getStatus() != Enums.AllocationStatus.RECOMMENDED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Allocation is already " + a.getStatus() + " and cannot be approved again");
        }
        ResourceRequest r = requests.findByIdForUpdate(a.getResourceRequest().getId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Resource request not found"));
        if (r.getStatus() == Enums.RequestStatus.REJECTED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot approve allocation for rejected request");
        }
        if (r.getShortage() < a.getQuantity()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Approval would over-allocate request #" + r.getId()
                    + " (remaining shortage: " + r.getShortage() + ", allocation: " + a.getQuantity() + ")");
        }

        Inventory i = inventory.findByIdForUpdate(a.getInventory().getId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Inventory not found"));
        if (i.getAvailableQuantity() < a.getQuantity()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Insufficient available stock (available: " + i.getAvailableQuantity()
                    + ", required: " + a.getQuantity() + ")");
        }

        i.setReservedQuantity(i.getReservedQuantity() + a.getQuantity());
        inventory.save(i);

        r.setFulfilledQuantity(r.getFulfilledQuantity() + a.getQuantity());
        recomputeRequestStatus(r);
        requests.save(r);

        a.setStatus(Enums.AllocationStatus.APPROVED);
        a.setApprovedBy(currentUser.getOptional().orElse(null));
        a.setApprovedAt(Instant.now());
        Allocation saved = allocations.save(a);

        auditService.record("ALLOCATION_APPROVED", "Allocation", saved.getId(),
            "Reserved " + saved.getQuantity() + " " + r.getResourceType()
                + " from " + i.getWarehouse().getName() + " for request #" + r.getId());
        eventPublisher.publishQueueEvent("ALLOCATION_APPROVED", "Allocation", String.valueOf(saved.getId()),
            Map.of("allocationId", saved.getId(), "requestId", r.getId(),
                "warehouseId", i.getWarehouse().getId(), "resourceType", r.getResourceType(),
                "quantity", saved.getQuantity()));
        metricsService.recordCount("AllocationsApproved", 1);
        metricsService.recordCount("UnitsReserved", saved.getQuantity());
        return saved;
    }

    @Transactional
    public Allocation rejectAllocation(Long id) {
        Allocation a = allocations.findByIdForUpdate(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Allocation not found"));
        if (a.getStatus() != Enums.AllocationStatus.RECOMMENDED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Only RECOMMENDED allocations can be rejected");
        }
        a.setStatus(Enums.AllocationStatus.REJECTED);
        Allocation saved = allocations.save(a);
        auditService.record("ALLOCATION_REJECTED", "Allocation", saved.getId(),
            "Rejected recommendation for request #" + a.getResourceRequest().getId());
        return saved;
    }

    @Transactional
    public Allocation cancelAllocation(Long id) {
        Allocation a = allocations.findByIdForUpdate(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Allocation not found"));
        if (a.getStatus() != Enums.AllocationStatus.APPROVED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Only APPROVED allocations can be cancelled");
        }
        shipments.findByAllocationId(id).ifPresent(sh -> {
            if (sh.getStatus() != Enums.ShipmentStatus.READY_FOR_DISPATCH) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cannot cancel allocation after shipment is " + sh.getStatus());
            }
            shipments.delete(sh);
        });

        ResourceRequest r = requests.findByIdForUpdate(a.getResourceRequest().getId()).orElseThrow();
        Inventory i = inventory.findByIdForUpdate(a.getInventory().getId()).orElseThrow();

        i.setReservedQuantity(Math.max(0, i.getReservedQuantity() - a.getQuantity()));
        inventory.save(i);

        r.setFulfilledQuantity(Math.max(0, r.getFulfilledQuantity() - a.getQuantity()));
        recomputeRequestStatus(r);
        requests.save(r);

        a.setStatus(Enums.AllocationStatus.CANCELLED);
        Allocation saved = allocations.save(a);

        auditService.record("ALLOCATION_CANCELLED", "Allocation", saved.getId(),
            "Released " + saved.getQuantity() + " reserved units back to " + i.getWarehouse().getName());
        return saved;
    }

    @Transactional
    public Shipment createShipment(Requests.ShipmentCreate d) {
        Allocation a = allocations.findByIdForUpdate(d.allocationId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Allocation not found"));
        if (a.getStatus() != Enums.AllocationStatus.APPROVED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Approve allocation before creating shipment");
        }
        if (shipments.existsByAllocationId(d.allocationId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Shipment already exists for this allocation");
        }
        Shipment s = new Shipment();
        s.setAllocation(a);
        s.setVehicleRef(d.vehicleRef());
        s.setDriverName(d.driverName());
        s.setDeliveryNotes(d.deliveryNotes());
        s.setCreatedBy(currentUser.getOptional().orElse(null));
        try {
            Shipment saved = shipments.saveAndFlush(s);
            auditService.record("SHIPMENT_CREATED", "Shipment", saved.getId(),
                "tracking=" + saved.getTrackingCode() + " allocation=#" + a.getId());
            return saved;
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Shipment already exists for this allocation");
        }
    }

    public List<Shipment> shipments() {
        return shipments.findAllByOrderByCreatedAtDescIdDesc();
    }

    @Transactional
    public Shipment updateShipment(Long id, Enums.ShipmentStatus newStatus, String deliveryNotes) {
        Shipment s = shipments.findByIdForUpdate(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Shipment not found"));
        Enums.ShipmentStatus current = s.getStatus();
        Set<Enums.ShipmentStatus> allowed = VALID_SHIPMENT_TRANSITIONS.getOrDefault(current, Set.of());
        if (!allowed.contains(newStatus)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Invalid shipment transition from " + current + " to " + newStatus);
        }

        Allocation a = s.getAllocation();
        Instant now = Instant.now();

        if (newStatus == Enums.ShipmentStatus.DISPATCHED) {
            Inventory i = inventory.findByIdForUpdate(a.getInventory().getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Inventory not found"));
            if (i.getReservedQuantity() < a.getQuantity()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Reserved stock mismatch; cannot dispatch shipment");
            }
            i.setReservedQuantity(i.getReservedQuantity() - a.getQuantity());
            i.setDispatchedQuantity(i.getDispatchedQuantity() + a.getQuantity());
            inventory.save(i);
            s.setDispatchedAt(now);
            metricsService.recordCount("ShipmentsDispatched", 1);
            eventPublisher.publishQueueEvent("SHIPMENT_DISPATCHED", "Shipment", String.valueOf(s.getId()),
                Map.of("shipmentId", s.getId(), "trackingCode", s.getTrackingCode(),
                    "warehouse", a.getWarehouse().getName(), "quantity", a.getQuantity(),
                    "resourceType", a.getResourceRequest().getResourceType()));
        } else if (newStatus == Enums.ShipmentStatus.IN_TRANSIT) {
            s.setInTransitAt(now);
        } else if (newStatus == Enums.ShipmentStatus.DELIVERED) {
            s.setDeliveredAt(now);
            metricsService.recordCount("ShipmentsDelivered", 1);
            eventPublisher.publishAlert(
                "ReliefGrid Delivery Completed: " + s.getTrackingCode(),
                "SHIPMENT_DELIVERED", "Shipment", String.valueOf(s.getId()),
                Map.of("shipmentId", s.getId(), "trackingCode", s.getTrackingCode(),
                    "emergency", a.getResourceRequest().getEmergency().getName(),
                    "quantity", a.getQuantity(), "resourceType", a.getResourceRequest().getResourceType()));
        }

        if (deliveryNotes != null && !deliveryNotes.isBlank()) {
            s.setDeliveryNotes(deliveryNotes.trim());
        }
        s.setStatus(newStatus);
        Shipment saved = shipments.save(s);

        auditService.record("SHIPMENT_STATUS_UPDATED", "Shipment", saved.getId(),
            current + " -> " + newStatus + " (" + saved.getTrackingCode() + ")");
        return saved;
    }

    public List<EventOutbox> recentEvents() {
        return outboxRepo.findTop50ByOrderByCreatedAtDescIdDesc();
    }

    public Map<String, Object> summary() {
        long activeEmergencies = emergencies.countByStatus(Enums.EmergencyStatus.ACTIVE);
        long availableUnits = inventory.sumAvailableUnits();
        long pendingRequests = requests.countByStatus(Enums.RequestStatus.PENDING);
        long partiallyFulfilled = requests.countByStatus(Enums.RequestStatus.PARTIALLY_FULFILLED);
        long activeShipments = shipments.countByStatusNot(Enums.ShipmentStatus.DELIVERED);
        long deliveredShipments = shipments.countByStatus(Enums.ShipmentStatus.DELIVERED);
        long criticalShortages = requests.countOpenShortagesByUrgency(Enums.Severity.CRITICAL);

        Map<String, Object> map = new LinkedHashMap<>();
        map.put("activeEmergencies", activeEmergencies);
        map.put("availableUnits", availableUnits);
        map.put("pendingRequests", pendingRequests);
        map.put("partiallyFulfilledRequests", partiallyFulfilled);
        map.put("activeShipments", activeShipments);
        map.put("deliveredShipments", deliveredShipments);
        map.put("criticalShortages", criticalShortages);
        allocationRuns.findFirstByOrderByCreatedAtDescIdDesc().ifPresent(r -> map.put("latestRun", r));
        return map;
    }

    private void recomputeRequestStatus(ResourceRequest r) {
        if (r.getFulfilledQuantity() <= 0) {
            r.setStatus(Enums.RequestStatus.PENDING);
        } else if (r.getShortage() == 0) {
            r.setStatus(Enums.RequestStatus.FULFILLED);
        } else {
            r.setStatus(Enums.RequestStatus.PARTIALLY_FULFILLED);
        }
    }
}
