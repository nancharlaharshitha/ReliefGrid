package com.reliefgrid.service;

import com.reliefgrid.model.*;
import com.reliefgrid.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Seeds synthetic demo data ONLY when reliefgrid.seed.enabled=true (dev/local-h2 profiles).
 * Never runs in production.
 */
@Component
@ConditionalOnProperty(name = "reliefgrid.seed.enabled", havingValue = "true")
public class DemoDataSeeder implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final AppUserRepository users;
    private final EmergencyRepository emergencies;
    private final WarehouseRepository warehouses;
    private final InventoryRepository inventory;
    private final ResourceRequestRepository requests;
    private final AllocationRepository allocations;
    private final ShipmentRepository shipments;
    private final AuditLogRepository auditLogs;
    private final PasswordEncoder encoder;

    public DemoDataSeeder(
        AppUserRepository users,
        EmergencyRepository emergencies,
        WarehouseRepository warehouses,
        InventoryRepository inventory,
        ResourceRequestRepository requests,
        AllocationRepository allocations,
        ShipmentRepository shipments,
        AuditLogRepository auditLogs,
        PasswordEncoder encoder
    ) {
        this.users = users;
        this.emergencies = emergencies;
        this.warehouses = warehouses;
        this.inventory = inventory;
        this.requests = requests;
        this.allocations = allocations;
        this.shipments = shipments;
        this.auditLogs = auditLogs;
        this.encoder = encoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.count() > 0 || emergencies.count() > 0) {
            return;
        }
        log.info("Seeding synthetic hackathon demo dataset (reliefgrid.seed.enabled=true)");

        AppUser coord = createUser("Ananya Rao", "coordinator@reliefgrid.demo", "DemoPass#123",
            Enums.Role.COORDINATOR, "State Disaster Management Authority");
        AppUser manager = createUser("Vikram Nair", "warehouse@reliefgrid.demo", "DemoPass#123",
            Enums.Role.WAREHOUSE_MANAGER, "Central Relief Logistics");
        AppUser ngo = createUser("Meera Krishnan", "ngo@reliefgrid.demo", "DemoPass#123",
            Enums.Role.NGO, "Seva Relief Foundation");

        // Synthetic Telangana / Andhra Pradesh coordinates
        Emergency e1 = createEmergency("Musi River Flood Response", "Old City, Hyderabad", "Flood",
            12500, Enums.Severity.CRITICAL, 17.3616, 78.4747,
            "Flash flooding affecting low-lying residential blocks. Immediate blankets and drinking water needed.", ngo);
        Emergency e2 = createEmergency("Khammam Cyclone Relief", "Khammam Urban", "Cyclone",
            8200, Enums.Severity.HIGH, 17.2473, 80.1514,
            "Power outage and roof damage across temporary shelters.", ngo);
        Emergency e3 = createEmergency("Warangal Supply Buffer", "Hanamkonda, Warangal", "Landslide",
            1400, Enums.Severity.LOW, 18.0000, 79.5882,
            "Preventative replenishment request submitted earlier for minor access disruption.", ngo);

        Warehouse w1 = createWarehouse("Hyderabad Central Depot", "Begumpet, Hyderabad",
            17.4435, 78.4691, 2000, 1400, 250.0, 45.0, manager);
        Warehouse w2 = createWarehouse("Vijayawada Regional Hub", "Vijayawada",
            16.5062, 80.6480, 1800, 1200, 350.0, 50.0, manager);
        Warehouse w3 = createWarehouse("Secunderabad Medical Store", "Secunderabad",
            17.4399, 78.4983, 1200, 900, 180.0, 40.0, manager);

        // Open inventory (availableQuantity equals exact baseline used by FCFS vs Priority-aware demo)
        addStock(w1, "Blankets", 600, 0);
        addStock(w1, "Drinking water", 900, 0);
        Inventory w1Food = addStock(w1, "Food packets", 900, 150);        // 750 available + 150 already dispatched
        addStock(w2, "Blankets", 500, 0);
        addStock(w2, "Drinking water", 800, 0);
        Inventory w2Shelter = addStock(w2, "Shelter kits", 400, 50);       // 350 available + 50 already in transit
        addStock(w3, "First-aid kits", 450, 0);
        addStock(w3, "Medicines", 600, 0);
        addStock(w3, "Blankets", 250, 0);

        // Intentionally submit a LOW urgency request FIRST so FCFS vs Priority-aware comparison is dramatic & real!
        createRequest(e3, "Blankets", 700, 100, Enums.Severity.LOW, 48,
            "Early low-urgency buffer order (arrived first).", ngo);
        createRequest(e3, "Drinking water", 650, 50, Enums.Severity.LOW, 48,
            "Early low-urgency water reserve.", ngo);
        createRequest(e1, "Blankets", 1000, 100, Enums.Severity.CRITICAL, 6,
            "Urgent night-shelter blankets for displaced families.", ngo);
        createRequest(e1, "Drinking water", 1200, 150, Enums.Severity.CRITICAL, 8,
            "Potable water drums for 12,500 residents.", ngo);
        createRequest(e1, "First-aid kits", 400, 50, Enums.Severity.CRITICAL, 5,
            "Trauma and waterborne-disease first-aid supplies.", ngo);
        createRequest(e2, "Food packets", 900, 150, Enums.Severity.HIGH, 14,
            "Ready-to-eat meals for cyclone shelters.", ngo);
        createRequest(e2, "Shelter kits", 400, 80, Enums.Severity.HIGH, 18,
            "Tarpaulins and repair kits.", ngo);
        createRequest(e2, "Medicines", 500, 50, Enums.Severity.HIGH, 16,
            "Essential antibiotics and ORS kits.", ngo);

        // Seed 2 realistic fulfilled lifecycle examples so Shipments & Audit screens demonstrate active tracking immediately
        ResourceRequest deliveredReq = createFulfilledRequest(e1, "Food packets", 150,
            Enums.Severity.CRITICAL, 6, "Initial rapid-response meal wave (completed).", ngo);
        Allocation deliveredAlloc = createApprovedAllocation(deliveredReq, w1, w1Food, 150, 97.4,
            9.2, 0.2, "Initial rapid-response dispatch approved by coordinator.", coord);
        Shipment deliveredShip = new Shipment();
        deliveredShip.setAllocation(deliveredAlloc);
        deliveredShip.setTrackingCode("RG-DEMO-DEL1");
        deliveredShip.setVehicleRef("TS-09-UB-4421");
        deliveredShip.setDriverName("Ramesh Kumar");
        deliveredShip.setStatus(Enums.ShipmentStatus.DELIVERED);
        deliveredShip.setDispatchedAt(Instant.now().minus(5, ChronoUnit.HOURS));
        deliveredShip.setInTransitAt(Instant.now().minus(4, ChronoUnit.HOURS));
        deliveredShip.setDeliveredAt(Instant.now().minus(3, ChronoUnit.HOURS));
        deliveredShip.setDeliveryNotes("Handed over to Old City relief camp coordinator.");
        deliveredShip.setCreatedBy(manager);
        shipments.save(deliveredShip);

        ResourceRequest transitReq = createFulfilledRequest(e2, "Shelter kits", 50,
            Enums.Severity.HIGH, 12, "Advance tarpaulin shipment dispatched ahead of peak storm.", ngo);
        Allocation transitAlloc = createApprovedAllocation(transitReq, w2, w2Shelter, 50, 76.2,
            97.8, 2.0, "Advance shelter kits approved from Vijayawada Regional Hub.", coord);
        Shipment transitShip = new Shipment();
        transitShip.setAllocation(transitAlloc);
        transitShip.setTrackingCode("RG-DEMO-TRN1");
        transitShip.setVehicleRef("AP-16-TR-8812");
        transitShip.setDriverName("Suresh Reddy");
        transitShip.setStatus(Enums.ShipmentStatus.IN_TRANSIT);
        transitShip.setDispatchedAt(Instant.now().minus(2, ChronoUnit.HOURS));
        transitShip.setInTransitAt(Instant.now().minus(1, ChronoUnit.HOURS));
        transitShip.setDeliveryNotes("En route via NH-65 toward Khammam Urban shelter.");
        transitShip.setCreatedBy(manager);
        shipments.save(transitShip);

        auditLogs.save(new AuditLog(coord.getEmail(), "ROLE_COORDINATOR", "DEMO_SEED_INITIALIZED",
            "System", "1", "Seeded synthetic emergencies, warehouses, open shortage requests, 1 IN_TRANSIT and 1 DELIVERED shipment."));

        log.info("Demo users seeded: {} / {} / {} (password: DemoPass#123)",
            coord.getEmail(), manager.getEmail(), ngo.getEmail());
    }

    private AppUser createUser(String name, String email, String pass, Enums.Role role, String org) {
        AppUser u = new AppUser();
        u.setFullName(name);
        u.setEmail(email);
        u.setPasswordHash(encoder.encode(pass));
        u.setRole(role);
        u.setOrganization(org);
        return users.save(u);
    }

    private Emergency createEmergency(String name, String loc, String type, int pop,
                                      Enums.Severity sev, Double lat, Double lon, String desc, AppUser by) {
        Emergency e = new Emergency();
        e.setName(name);
        e.setLocation(loc);
        e.setEmergencyType(type);
        e.setAffectedPopulation(pop);
        e.setSeverity(sev);
        e.setLatitude(lat);
        e.setLongitude(lon);
        e.setDescription(desc);
        e.setCreatedBy(by);
        return emergencies.save(e);
    }

    private Warehouse createWarehouse(String name, String loc, Double lat, Double lon,
                                      int dispatchCap, int transportCap, double maxDist, double speed, AppUser by) {
        Warehouse w = new Warehouse();
        w.setName(name);
        w.setLocation(loc);
        w.setLatitude(lat);
        w.setLongitude(lon);
        w.setDispatchCapacityPerRun(dispatchCap);
        w.setTransportCapacityPerRun(transportCap);
        w.setMaxDeliveryDistanceKm(maxDist);
        w.setAvgSpeedKmh(speed);
        w.setManagedBy(by);
        return warehouses.save(w);
    }

    private Inventory addStock(Warehouse w, String resource, int totalQty, int dispatchedQty) {
        Inventory i = new Inventory();
        i.setWarehouse(w);
        i.setResourceType(resource);
        i.setTotalQuantity(totalQty);
        i.setDispatchedQuantity(dispatchedQty);
        return inventory.save(i);
    }

    private ResourceRequest createRequest(Emergency e, String resource, int required, int local,
                                          Enums.Severity urgency, int hours, String notes, AppUser by) {
        ResourceRequest r = new ResourceRequest();
        r.setEmergency(e);
        r.setResourceType(resource);
        r.setRequiredQuantity(required);
        r.setLocallyAvailable(local);
        r.setUrgency(urgency);
        r.setHoursToDeadline(hours);
        r.setNotes(notes);
        r.setRequestedBy(by);
        return requests.save(r);
    }

    private ResourceRequest createFulfilledRequest(Emergency e, String resource, int required,
                                                   Enums.Severity urgency, int hours, String notes, AppUser by) {
        ResourceRequest r = new ResourceRequest();
        r.setEmergency(e);
        r.setResourceType(resource);
        r.setRequiredQuantity(required);
        r.setLocallyAvailable(0);
        r.setFulfilledQuantity(required);
        r.setUrgency(urgency);
        r.setHoursToDeadline(hours);
        r.setStatus(Enums.RequestStatus.FULFILLED);
        r.setNotes(notes);
        r.setRequestedBy(by);
        return requests.save(r);
    }

    private Allocation createApprovedAllocation(ResourceRequest r, Warehouse w, Inventory i, int qty,
                                                double score, Double distKm, Double etaHours,
                                                String explanation, AppUser approver) {
        Allocation a = new Allocation();
        a.setResourceRequest(r);
        a.setWarehouse(w);
        a.setInventory(i);
        a.setQuantity(qty);
        a.setPriorityScore(score);
        a.setDistanceKm(distKm);
        a.setEstimatedTransitHours(etaHours);
        a.setDeliveryFeasible(true);
        a.setExplanation(explanation);
        a.setStatus(Enums.AllocationStatus.APPROVED);
        a.setApprovedBy(approver);
        a.setApprovedAt(Instant.now().minus(5, ChronoUnit.HOURS));
        return allocations.save(a);
    }
}
