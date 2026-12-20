package com.reliefgrid;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.reliefgrid.model.*;
import com.reliefgrid.repository.*;
import com.reliefgrid.service.AllocationEngine;
import com.reliefgrid.service.ReliefGridService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReliefGridIntegrationTest {

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper om;
    @Autowired private AppUserRepository userRepo;
    @Autowired private EmergencyRepository emergencyRepo;
    @Autowired private WarehouseRepository warehouseRepo;
    @Autowired private InventoryRepository inventoryRepo;
    @Autowired private ResourceRequestRepository requestRepo;
    @Autowired private AllocationRepository allocationRepo;
    @Autowired private AllocationRunRepository runRepo;
    @Autowired private ShipmentRepository shipmentRepo;
    @Autowired private AttachmentRepository attachmentRepo;
    @Autowired private AuditLogRepository auditRepo;
    @Autowired private EventOutboxRepository outboxRepo;
    @Autowired private AllocationEngine allocationEngine;
    @Autowired private ReliefGridService service;

    @BeforeEach
    void cleanDb() {
        outboxRepo.deleteAll();
        auditRepo.deleteAll();
        attachmentRepo.deleteAll();
        shipmentRepo.deleteAll();
        allocationRepo.deleteAll();
        runRepo.deleteAll();
        requestRepo.deleteAll();
        inventoryRepo.deleteAll();
        warehouseRepo.deleteAll();
        emergencyRepo.deleteAll();
        userRepo.deleteAll();
    }

    private String registerAndGetToken(String name, String email, String role) throws Exception {
        String body = """
            {"fullName":"%s","email":"%s","password":"StrongPassword#1","role":"%s","organization":"Test Org"}
            """.formatted(name, email, role);
        MvcResult res = mvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated())
            .andReturn();
        return om.readTree(res.getResponse().getContentAsString()).get("token").asText();
    }

    @Test
    void enforcesAuthenticationAndRoleBasedAccess() throws Exception {
        // Unauthenticated blocked
        mvc.perform(get("/api/emergencies")).andExpect(status().isUnauthorized());
        // Public health works
        mvc.perform(get("/api/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));

        String ngoToken = registerAndGetToken("NGO User", "ngo@test.org", "NGO");
        String whToken = registerAndGetToken("WH Manager", "wh@test.org", "WAREHOUSE_MANAGER");
        String coordToken = registerAndGetToken("Coordinator", "coord@test.org", "COORDINATOR");

        // NGO can create emergency, cannot create warehouse or generate allocations
        mvc.perform(post("/api/emergencies")
                .header("Authorization", "Bearer " + ngoToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"name":"Flood A","location":"Zone 1","emergencyType":"Flood","affectedPopulation":3000,"severity":"CRITICAL"}
                    """))
            .andExpect(status().isCreated());

        mvc.perform(post("/api/warehouses")
                .header("Authorization", "Bearer " + ngoToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"name":"Depot 1","location":"City","dispatchCapacityPerRun":500}
                    """))
            .andExpect(status().isForbidden());

        mvc.perform(post("/api/allocations/generate")
                .header("Authorization", "Bearer " + whToken))
            .andExpect(status().isForbidden());

        // Warehouse manager can create warehouse
        mvc.perform(post("/api/warehouses")
                .header("Authorization", "Bearer " + whToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"name":"Depot 1","location":"City","dispatchCapacityPerRun":500}
                    """))
            .andExpect(status().isCreated());

        // Coordinator can read audit logs; NGO cannot
        mvc.perform(get("/api/audit-logs").header("Authorization", "Bearer " + ngoToken))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/audit-logs").header("Authorization", "Bearer " + coordToken))
            .andExpect(status().isOk());
    }

    @Test
    void allocationEnforcesDispatchTransportAndFeasibilityAndBeatsFcfsOnCritical() {
        Emergency closeCrit = new Emergency();
        closeCrit.setName("Close Flood"); closeCrit.setLocation("Hyderabad"); closeCrit.setEmergencyType("Flood");
        closeCrit.setAffectedPopulation(10000); closeCrit.setSeverity(Enums.Severity.CRITICAL);
        closeCrit.setLatitude(17.3616); closeCrit.setLongitude(78.4747);
        closeCrit = emergencyRepo.save(closeCrit);

        Emergency earlyLow = new Emergency();
        earlyLow.setName("Early Buffer"); earlyLow.setLocation("Nearby Town"); earlyLow.setEmergencyType("Other");
        earlyLow.setAffectedPopulation(500); earlyLow.setSeverity(Enums.Severity.LOW);
        earlyLow.setLatitude(17.4000); earlyLow.setLongitude(78.5000);
        earlyLow = emergencyRepo.save(earlyLow);

        // Warehouse capped at transport capacity 300 (smaller than stock 500 and dispatch cap 400)
        Warehouse nearWh = new Warehouse();
        nearWh.setName("Near Depot"); nearWh.setLocation("Hyderabad");
        nearWh.setLatitude(17.4435); nearWh.setLongitude(78.4691);
        nearWh.setDispatchCapacityPerRun(400); nearWh.setTransportCapacityPerRun(300);
        nearWh.setMaxDeliveryDistanceKm(100.0); nearWh.setAvgSpeedKmh(45.0);
        nearWh = warehouseRepo.save(nearWh);

        // Too-far warehouse (over maxDeliveryDistanceKm=100)
        Warehouse farWh = new Warehouse();
        farWh.setName("Far Depot"); farWh.setLocation("Distant City");
        farWh.setLatitude(19.0760); farWh.setLongitude(72.8777); // Mumbai (~620km away)
        farWh.setDispatchCapacityPerRun(1000); farWh.setTransportCapacityPerRun(1000);
        farWh.setMaxDeliveryDistanceKm(100.0); farWh.setAvgSpeedKmh(45.0);
        farWh = warehouseRepo.save(farWh);

        Inventory nearInv = new Inventory(); nearInv.setWarehouse(nearWh); nearInv.setResourceType("Blankets"); nearInv.setTotalQuantity(500);
        inventoryRepo.save(nearInv);
        Inventory farInv = new Inventory(); farInv.setWarehouse(farWh); farInv.setResourceType("Blankets"); farInv.setTotalQuantity(500);
        inventoryRepo.save(farInv);

        // Low-urgency request inserted FIRST
        ResourceRequest rLow = new ResourceRequest();
        rLow.setEmergency(earlyLow); rLow.setResourceType("Blankets"); rLow.setRequiredQuantity(300);
        rLow.setLocallyAvailable(0); rLow.setUrgency(Enums.Severity.LOW); rLow.setHoursToDeadline(48);
        requestRepo.save(rLow);

        // Critical request inserted SECOND
        ResourceRequest rCrit = new ResourceRequest();
        rCrit.setEmergency(closeCrit); rCrit.setResourceType("Blankets"); rCrit.setRequiredQuantity(300);
        rCrit.setLocallyAvailable(0); rCrit.setUrgency(Enums.Severity.CRITICAL); rCrit.setHoursToDeadline(6);
        requestRepo.save(rCrit);

        AllocationEngine.RunResult result = allocationEngine.generate();

        // Priority respects transport cap (300), skips Mumbai depot (infeasible), and fulfills CRITICAL first!
        assertEquals(300, result.priorityAllocated());
        assertEquals(300, result.priorityMetrics().criticalFulfilled());
        assertEquals(0, result.fcfsMetrics().criticalFulfilled());
        assertTrue(result.infeasibleCount() > 0, "Expected distant warehouse to be skipped as infeasible");
        assertTrue(result.priorityMetrics().weightedScore() > result.fcfsMetrics().weightedScore());
        assertEquals(1, runRepo.count(), "Run metrics should be persisted in allocation_runs");
    }

    @Test
    void preventsDuplicateReservationsAndOverAllocationUnderConcurrency() throws Exception {
        Emergency e = new Emergency();
        e.setName("Concurrent Flood"); e.setLocation("Sector 9"); e.setEmergencyType("Flood");
        e.setAffectedPopulation(4000); e.setSeverity(Enums.Severity.CRITICAL);
        e = emergencyRepo.save(e);

        Warehouse w = new Warehouse();
        w.setName("Main Depot"); w.setLocation("Central");
        w.setDispatchCapacityPerRun(1000); w.setTransportCapacityPerRun(1000);
        w = warehouseRepo.save(w);

        Inventory inv = new Inventory();
        inv.setWarehouse(w); inv.setResourceType("Water"); inv.setTotalQuantity(100);
        inv = inventoryRepo.save(inv);

        ResourceRequest req = new ResourceRequest();
        req.setEmergency(e); req.setResourceType("Water"); req.setRequiredQuantity(100);
        req.setLocallyAvailable(0); req.setUrgency(Enums.Severity.CRITICAL); req.setHoursToDeadline(6);
        req = requestRepo.save(req);

        // Create TWO competing recommendations each trying to claim 80 units from a 100-unit inventory
        Allocation a1 = new Allocation();
        a1.setResourceRequest(req); a1.setWarehouse(w); a1.setInventory(inv);
        a1.setQuantity(80); a1.setPriorityScore(90);
        a1 = allocationRepo.save(a1);

        Allocation a2 = new Allocation();
        a2.setResourceRequest(req); a2.setWarehouse(w); a2.setInventory(inv);
        a2.setQuantity(80); a2.setPriorityScore(85);
        a2 = allocationRepo.save(a2);

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();

        List<Long> ids = List.of(a1.getId(), a2.getId());
        List<Future<?>> futures = new ArrayList<>();
        for (Long id : ids) {
            futures.add(pool.submit(() -> {
                try {
                    start.await();
                    service.approve(id);
                    succeeded.incrementAndGet();
                } catch (Exception ex) {
                    failed.incrementAndGet();
                }
            }));
        }
        start.countDown();
        for (Future<?> f : futures) f.get(10, TimeUnit.SECONDS);
        pool.shutdown();

        assertEquals(1, succeeded.get(), "Exactly one approval must succeed");
        assertEquals(1, failed.get(), "Second competing approval must fail");

        Inventory reloaded = inventoryRepo.findById(inv.getId()).orElseThrow();
        assertEquals(80, reloaded.getReservedQuantity());
        assertEquals(20, reloaded.getAvailableQuantity());
    }

    @Test
    void endToEndApprovalShipmentStateMachineAndInventoryAccounting() throws Exception {
        String coordToken = registerAndGetToken("Coord", "c2@test.org", "COORDINATOR");
        String whToken = registerAndGetToken("WH", "w2@test.org", "WAREHOUSE_MANAGER");

        MvcResult emRes = mvc.perform(post("/api/emergencies")
                .header("Authorization", "Bearer " + coordToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"name":"Cyclone Z","location":"Coast","emergencyType":"Cyclone","affectedPopulation":5000,"severity":"CRITICAL"}
                    """))
            .andExpect(status().isCreated()).andReturn();
        long emId = om.readTree(emRes.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(post("/api/requests")
                .header("Authorization", "Bearer " + coordToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"emergencyId":%d,"resourceType":"Blankets","requiredQuantity":200,"locallyAvailable":50,"urgency":"CRITICAL","hoursToDeadline":8}
                    """.formatted(emId)))
            .andExpect(status().isCreated());

        MvcResult whRes = mvc.perform(post("/api/warehouses")
                .header("Authorization", "Bearer " + whToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"name":"Hub 1","location":"Coast","dispatchCapacityPerRun":500,"transportCapacityPerRun":500}
                    """))
            .andExpect(status().isCreated()).andReturn();
        long whId = om.readTree(whRes.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(post("/api/inventory")
                .header("Authorization", "Bearer " + whToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"warehouseId":%d,"resourceType":"blankets","totalQuantity":300}
                    """.formatted(whId)))
            .andExpect(status().isOk());

        // Generate allocation (case-insensitive resource match "Blankets" vs "blankets")
        MvcResult genRes = mvc.perform(post("/api/allocations/generate")
                .header("Authorization", "Bearer " + coordToken))
            .andExpect(status().isOk()).andReturn();
        JsonNode genJson = om.readTree(genRes.getResponse().getContentAsString());
        assertEquals(150, genJson.get("priorityAllocated").asInt());
        long allocId = genJson.get("recommendations").get(0).get("allocationId").asLong();

        // Approve allocation
        mvc.perform(post("/api/allocations/" + allocId + "/approve")
                .header("Authorization", "Bearer " + coordToken))
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("APPROVED"));

        // Duplicate approve must conflict (409)
        mvc.perform(post("/api/allocations/" + allocId + "/approve")
                .header("Authorization", "Bearer " + coordToken))
            .andExpect(status().isConflict());

        // Re-running generate must NOT re-allocate already approved shortage!
        MvcResult regen = mvc.perform(post("/api/allocations/generate")
                .header("Authorization", "Bearer " + coordToken))
            .andExpect(status().isOk()).andReturn();
        assertEquals(0, om.readTree(regen.getResponse().getContentAsString()).get("totalShortage").asInt());

        // Create shipment
        MvcResult shRes = mvc.perform(post("/api/shipments")
                .header("Authorization", "Bearer " + whToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"allocationId":%d,"vehicleRef":"TS-01-9999","driverName":"Ravi"}
                    """.formatted(allocId)))
            .andExpect(status().isCreated()).andReturn();
        long shId = om.readTree(shRes.getResponse().getContentAsString()).get("id").asLong();

        // Duplicate shipment blocked (409)
        mvc.perform(post("/api/shipments?allocationId=" + allocId)
                .header("Authorization", "Bearer " + whToken))
            .andExpect(status().isConflict());

        // Skip transition blocked: READY_FOR_DISPATCH -> DELIVERED must return 409
        mvc.perform(patch("/api/shipments/" + shId + "/status")
                .header("Authorization", "Bearer " + whToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"status":"DELIVERED"}
                    """))
            .andExpect(status().isConflict());

        // Valid sequential lifecycle
        mvc.perform(patch("/api/shipments/" + shId + "/status")
                .header("Authorization", "Bearer " + whToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"status":"DISPATCHED"}
                    """))
            .andExpect(status().isOk());

        // Double dispatch blocked (409)
        mvc.perform(patch("/api/shipments/" + shId + "/status")
                .header("Authorization", "Bearer " + whToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"status":"DISPATCHED"}
                    """))
            .andExpect(status().isConflict());

        mvc.perform(patch("/api/shipments/" + shId + "/status")
                .header("Authorization", "Bearer " + whToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"status":"IN_TRANSIT"}
                    """))
            .andExpect(status().isOk());
        mvc.perform(patch("/api/shipments/" + shId + "/status")
                .header("Authorization", "Bearer " + whToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"status":"DELIVERED"}
                    """))
            .andExpect(status().isOk());

        // Verify exact inventory math: total=300, reserved=0, dispatched=150, available=150
        Inventory inv = inventoryRepo.findByWarehouseIdOrderByResourceTypeAsc(whId).get(0);
        assertEquals(0, inv.getReservedQuantity());
        assertEquals(150, inv.getDispatchedQuantity());
        assertEquals(150, inv.getAvailableQuantity());
    }

    @Test
    void khammamMedicinesReserves450ZeroesShortageAndDeduplicatesTransitions() throws Exception {
        String coordToken = registerAndGetToken("Coord M", "cm@test.org", "COORDINATOR");
        String whToken = registerAndGetToken("WH M", "wm@test.org", "WAREHOUSE_MANAGER");

        // Exact evaluator scenario: Khammam Cyclone Relief -> Medicines (500 required, 50 local -> 450 shortage)
        MvcResult emRes = mvc.perform(post("/api/emergencies")
                .header("Authorization", "Bearer " + coordToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"name":"Khammam Cyclone Relief","location":"Khammam Urban","emergencyType":"Cyclone","affectedPopulation":8200,"severity":"HIGH","latitude":17.2473,"longitude":80.1514}
                    """))
            .andExpect(status().isCreated()).andReturn();
        long emId = om.readTree(emRes.getResponse().getContentAsString()).get("id").asLong();

        MvcResult reqRes = mvc.perform(post("/api/requests")
                .header("Authorization", "Bearer " + coordToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"emergencyId":%d,"resourceType":"Medicines","requiredQuantity":500,"locallyAvailable":50,"urgency":"HIGH","hoursToDeadline":16}
                    """.formatted(emId)))
            .andExpect(status().isCreated()).andReturn();
        long reqId = om.readTree(reqRes.getResponse().getContentAsString()).get("id").asLong();

        MvcResult whRes = mvc.perform(post("/api/warehouses")
                .header("Authorization", "Bearer " + whToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"name":"Secunderabad Medical Store","location":"Secunderabad","dispatchCapacityPerRun":1200,"transportCapacityPerRun":900,"maxDeliveryDistanceKm":180,"avgSpeedKmh":40,"latitude":17.4399,"longitude":78.4983}
                    """))
            .andExpect(status().isCreated()).andReturn();
        long whId = om.readTree(whRes.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(post("/api/inventory")
                .header("Authorization", "Bearer " + whToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"warehouseId":%d,"resourceType":"Medicines","totalQuantity":600}
                    """.formatted(whId)))
            .andExpect(status().isOk());

        // Generate recommendation -> must pick 450 units from Secunderabad Medical Store (ETA ~4.4h <= 16h)
        MvcResult genRes = mvc.perform(post("/api/allocations/generate")
                .header("Authorization", "Bearer " + coordToken))
            .andExpect(status().isOk()).andReturn();
        JsonNode rec = om.readTree(genRes.getResponse().getContentAsString()).get("recommendations").get(0);
        long allocId = rec.get("allocationId").asLong();
        assertEquals(450, rec.get("quantity").asInt());
        assertEquals("Secunderabad Medical Store", rec.get("warehouseName").asText());
        assertTrue(rec.get("estimatedTransitHours").asDouble() > 4.0 && rec.get("estimatedTransitHours").asDouble() < 5.0);

        // Approve -> reserves exactly 450 units and drives request shortage to 0 (FULFILLED)
        mvc.perform(post("/api/allocations/" + allocId + "/approve")
                .header("Authorization", "Bearer " + coordToken))
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("APPROVED"));

        Inventory afterApprove = inventoryRepo.findByWarehouseIdOrderByResourceTypeAsc(whId).get(0);
        assertEquals(450, afterApprove.getReservedQuantity());
        assertEquals(0, afterApprove.getDispatchedQuantity());
        assertEquals(150, afterApprove.getAvailableQuantity());

        ResourceRequest reqAfterApprove = requestRepo.findById(reqId).orElseThrow();
        assertEquals(450, reqAfterApprove.getFulfilledQuantity());
        assertEquals(0, reqAfterApprove.getShortage());
        assertEquals(Enums.RequestStatus.FULFILLED, reqAfterApprove.getStatus());

        // Create shipment and run full lifecycle with repeated status updates blocked (409)
        MvcResult shRes = mvc.perform(post("/api/shipments")
                .header("Authorization", "Bearer " + whToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"allocationId":%d,"vehicleRef":"TS-08-MED-101","driverName":"Prakash"}
                    """.formatted(allocId)))
            .andExpect(status().isCreated()).andReturn();
        long shId = om.readTree(shRes.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(patch("/api/shipments/" + shId + "/status").header("Authorization", "Bearer " + whToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"DISPATCHED\"}"))
            .andExpect(status().isOk());
        mvc.perform(patch("/api/shipments/" + shId + "/status").header("Authorization", "Bearer " + whToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"DISPATCHED\"}"))
            .andExpect(status().isConflict());

        mvc.perform(patch("/api/shipments/" + shId + "/status").header("Authorization", "Bearer " + whToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"IN_TRANSIT\"}"))
            .andExpect(status().isOk());
        mvc.perform(patch("/api/shipments/" + shId + "/status").header("Authorization", "Bearer " + whToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"IN_TRANSIT\"}"))
            .andExpect(status().isConflict());

        mvc.perform(patch("/api/shipments/" + shId + "/status").header("Authorization", "Bearer " + whToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"DELIVERED\"}"))
            .andExpect(status().isOk());
        mvc.perform(patch("/api/shipments/" + shId + "/status").header("Authorization", "Bearer " + whToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"DELIVERED\"}"))
            .andExpect(status().isConflict());

        // Single exact inventory deduction after repeated updates
        Inventory afterDelivery = inventoryRepo.findByWarehouseIdOrderByResourceTypeAsc(whId).get(0);
        assertEquals(0, afterDelivery.getReservedQuantity());
        assertEquals(450, afterDelivery.getDispatchedQuantity());
        assertEquals(150, afterDelivery.getAvailableQuantity());

        // Shipment persists cleanly on re-fetch (refresh simulation)
        mvc.perform(get("/api/shipments").header("Authorization", "Bearer " + coordToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].status").value("DELIVERED"))
            .andExpect(jsonPath("$[0].allocation.quantity").value(450));
    }

    @Test
    void emergencyAttachmentUploadIsScopedAndDownloadable() throws Exception {
        String ngoToken = registerAndGetToken("NGO Files", "ngof@test.org", "NGO");

        MvcResult em1Res = mvc.perform(post("/api/emergencies").header("Authorization", "Bearer " + ngoToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Flood 1\",\"location\":\"Zone A\",\"emergencyType\":\"Flood\",\"affectedPopulation\":500,\"severity\":\"HIGH\"}"))
            .andExpect(status().isCreated()).andReturn();
        long em1 = om.readTree(em1Res.getResponse().getContentAsString()).get("id").asLong();

        MvcResult em2Res = mvc.perform(post("/api/emergencies").header("Authorization", "Bearer " + ngoToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Flood 2\",\"location\":\"Zone B\",\"emergencyType\":\"Flood\",\"affectedPopulation\":800,\"severity\":\"MEDIUM\"}"))
            .andExpect(status().isCreated()).andReturn();
        long em2 = om.readTree(em2Res.getResponse().getContentAsString()).get("id").asLong();

        byte[] content = "Field assessment report for Zone A flood relief.".getBytes();
        org.springframework.mock.web.MockMultipartFile file = new org.springframework.mock.web.MockMultipartFile(
            "file", "zone-a-report.txt", "text/plain", content);

        MvcResult upRes = mvc.perform(multipart("/api/attachments")
                .file(file)
                .param("entityType", "EMERGENCY")
                .param("entityId", String.valueOf(em1))
                .header("Authorization", "Bearer " + ngoToken))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.fileName").value("zone-a-report.txt"))
            .andExpect(jsonPath("$.storageProvider").value("LOCAL"))
            .andReturn();
        long attId = om.readTree(upRes.getResponse().getContentAsString()).get("id").asLong();

        // Visible ONLY under emergency 1, NOT leaked to emergency 2
        mvc.perform(get("/api/attachments").param("entityType", "EMERGENCY").param("entityId", String.valueOf(em1))
                .header("Authorization", "Bearer " + ngoToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].fileName").value("zone-a-report.txt"));

        mvc.perform(get("/api/attachments").param("entityType", "EMERGENCY").param("entityId", String.valueOf(em2))
                .header("Authorization", "Bearer " + ngoToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(0));

        // Download returns exact bytes
        MvcResult dl = mvc.perform(get("/api/attachments/" + attId + "/download")
                .header("Authorization", "Bearer " + ngoToken))
            .andExpect(status().isOk())
            .andReturn();
        assertArrayEquals(content, dl.getResponse().getContentAsByteArray());
    }

    @Test
    void systemStatusReportsHonestDatabaseAndStorageMetadata() throws Exception {
        String coordToken = registerAndGetToken("Coord Sys", "csys@test.org", "COORDINATOR");
        mvc.perform(get("/api/system/status").header("Authorization", "Bearer " + coordToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.databaseEngine").value("H2 (In-Memory)"))
            .andExpect(jsonPath("$.databasePersistent").value(false))
            .andExpect(jsonPath("$.fileStorageMode").value("Server Disk"))
            .andExpect(jsonPath("$.eventMode").value("DB Outbox"))
            .andExpect(jsonPath("$.awsEnabled").value(false));
    }
}
