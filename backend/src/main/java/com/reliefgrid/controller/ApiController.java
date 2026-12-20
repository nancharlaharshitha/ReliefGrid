package com.reliefgrid.controller;

import com.reliefgrid.aws.AwsProperties;
import com.reliefgrid.aws.CloudWatchMetricsService;
import com.reliefgrid.aws.EventPublisherService;
import com.reliefgrid.aws.StorageService;
import com.reliefgrid.dto.Requests;
import com.reliefgrid.model.*;
import com.reliefgrid.service.*;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ApiController {
    private final ReliefGridService service;
    private final AllocationEngine engine;
    private final AttachmentService attachments;
    private final AuditService auditService;
    private final AwsProperties awsProps;
    private final StorageService storageService;
    private final EventPublisherService eventPublisher;
    private final CloudWatchMetricsService metricsService;
    private final DataSource dataSource;
    private final boolean seedEnabled;

    public ApiController(
        ReliefGridService service,
        AllocationEngine engine,
        AttachmentService attachments,
        AuditService auditService,
        AwsProperties awsProps,
        StorageService storageService,
        EventPublisherService eventPublisher,
        CloudWatchMetricsService metricsService,
        DataSource dataSource,
        @Value("${reliefgrid.seed.enabled:false}") boolean seedEnabled
    ) {
        this.service = service;
        this.engine = engine;
        this.attachments = attachments;
        this.auditService = auditService;
        this.awsProps = awsProps;
        this.storageService = storageService;
        this.eventPublisher = eventPublisher;
        this.metricsService = metricsService;
        this.dataSource = dataSource;
        this.seedEnabled = seedEnabled;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of("status", "UP", "application", "ReliefGrid", "awsEnabled", awsProps.isEnabled());
    }

    @GetMapping("/system/status")
    public Map<String, Object> systemStatus() {
        String dbProduct = "Unknown";
        String jdbcUrl = "";
        try (Connection c = dataSource.getConnection()) {
            dbProduct = c.getMetaData().getDatabaseProductName();
            jdbcUrl = c.getMetaData().getURL() == null ? "" : c.getMetaData().getURL();
        } catch (Exception ignored) {
            // Leave defaults if metadata cannot be read
        }
        boolean inMemoryH2 = dbProduct.toLowerCase().contains("h2") && jdbcUrl.contains(":mem:");
        String databaseLabel = inMemoryH2 ? "H2 (In-Memory)" : dbProduct;

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("awsEnabled", awsProps.isEnabled());
        m.put("region", awsProps.getRegion());
        m.put("databaseEngine", databaseLabel);
        m.put("databasePersistent", !inMemoryH2);
        m.put("fileStorageMode", storageService.isS3Active() ? "AWS S3" : "Server Disk");
        m.put("eventMode", (eventPublisher.isSqsActive() || eventPublisher.isSnsActive()) ? "AWS SQS/SNS" : "DB Outbox");
        m.put("s3Active", storageService.isS3Active());
        m.put("sqsActive", eventPublisher.isSqsActive());
        m.put("snsActive", eventPublisher.isSnsActive());
        m.put("cloudWatchActive", metricsService.isCloudWatchActive());
        m.put("demoMode", seedEnabled);
        return m;
    }

    @GetMapping("/dashboard/summary")
    public Map<String, Object> summary() {
        return service.summary();
    }

    // --- Emergencies ---
    @GetMapping("/emergencies")
    public List<Emergency> emergencies() {
        return service.emergencies();
    }

    @PostMapping("/emergencies")
    @PreAuthorize("hasAnyRole('NGO', 'COORDINATOR')")
    public ResponseEntity<Emergency> createEmergency(@Valid @RequestBody Requests.EmergencyCreate d) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createEmergency(d));
    }

    @PatchMapping("/emergencies/{id}/status")
    @PreAuthorize("hasRole('COORDINATOR')")
    public Emergency updateEmergencyStatus(@PathVariable Long id, @Valid @RequestBody Requests.EmergencyStatusUpdate d) {
        return service.updateEmergencyStatus(id, d.status());
    }

    // --- Resource Requests ---
    @GetMapping("/requests")
    public List<ResourceRequest> requests() {
        return service.requests();
    }

    @PostMapping("/requests")
    @PreAuthorize("hasAnyRole('NGO', 'COORDINATOR')")
    public ResponseEntity<ResourceRequest> createRequest(@Valid @RequestBody Requests.ResourceRequestCreate d) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createRequest(d));
    }

    @PatchMapping("/requests/{id}/status")
    @PreAuthorize("hasRole('COORDINATOR')")
    public ResourceRequest updateRequestStatus(@PathVariable Long id, @Valid @RequestBody Requests.RequestStatusUpdate d) {
        return service.updateRequestStatus(id, d.status());
    }

    // --- Warehouses & Inventory ---
    @GetMapping("/warehouses")
    public List<Warehouse> warehouses() {
        return service.warehouses();
    }

    @PostMapping("/warehouses")
    @PreAuthorize("hasAnyRole('WAREHOUSE_MANAGER', 'COORDINATOR')")
    public ResponseEntity<Warehouse> createWarehouse(@Valid @RequestBody Requests.WarehouseCreate d) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createWarehouse(d));
    }

    @GetMapping("/inventory")
    public List<Inventory> inventory() {
        return service.inventory();
    }

    @PostMapping("/inventory")
    @PreAuthorize("hasAnyRole('WAREHOUSE_MANAGER', 'COORDINATOR')")
    public Inventory addInventory(@Valid @RequestBody Requests.InventoryCreate d) {
        return service.addInventory(d);
    }

    @PatchMapping("/inventory/{id}/adjust")
    @PreAuthorize("hasAnyRole('WAREHOUSE_MANAGER', 'COORDINATOR')")
    public Inventory adjustInventory(@PathVariable Long id, @Valid @RequestBody Requests.InventoryAdjust d) {
        return service.adjustInventory(id, d);
    }

    // --- Allocation Engine & Approvals ---
    @PostMapping("/allocations/generate")
    @PreAuthorize("hasRole('COORDINATOR')")
    public AllocationEngine.RunResult generate() {
        return engine.generate();
    }

    @GetMapping("/allocations")
    public List<Allocation> allocations() {
        return service.allocations();
    }

    @GetMapping("/allocations/runs")
    public List<AllocationRun> allocationRuns() {
        return service.allocationRuns();
    }

    @PostMapping("/allocations/{id}/approve")
    @PreAuthorize("hasRole('COORDINATOR')")
    public Allocation approve(@PathVariable Long id) {
        return service.approve(id);
    }

    @PostMapping("/allocations/{id}/reject")
    @PreAuthorize("hasRole('COORDINATOR')")
    public Allocation reject(@PathVariable Long id) {
        return service.rejectAllocation(id);
    }

    @PostMapping("/allocations/{id}/cancel")
    @PreAuthorize("hasRole('COORDINATOR')")
    public Allocation cancel(@PathVariable Long id) {
        return service.cancelAllocation(id);
    }

    // --- Shipments ---
    @GetMapping("/shipments")
    public List<Shipment> shipments() {
        return service.shipments();
    }

    @PostMapping("/shipments")
    @PreAuthorize("hasAnyRole('WAREHOUSE_MANAGER', 'COORDINATOR')")
    public ResponseEntity<Shipment> createShipment(
        @RequestParam(required = false) Long allocationId,
        @RequestBody(required = false) Requests.ShipmentCreate body
    ) {
        Requests.ShipmentCreate req = body != null ? body :
            new Requests.ShipmentCreate(allocationId, null, null, null);
        if (req.allocationId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "allocationId is required");
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createShipment(req));
    }

    @PatchMapping("/shipments/{id}/status")
    @PreAuthorize("hasAnyRole('WAREHOUSE_MANAGER', 'COORDINATOR')")
    public Shipment updateShipment(@PathVariable Long id, @Valid @RequestBody Requests.ShipmentStatusUpdate d) {
        return service.updateShipment(id, d.status(), d.deliveryNotes());
    }

    // --- Attachments (S3 / Local Fallback) ---
    @PostMapping(value = "/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('NGO', 'WAREHOUSE_MANAGER', 'COORDINATOR')")
    public ResponseEntity<AttachmentService.AttachmentView> uploadAttachment(
        @RequestParam Enums.AttachmentEntityType entityType,
        @RequestParam Long entityId,
        @RequestParam("file") MultipartFile file
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(attachments.upload(entityType, entityId, file));
    }

    @GetMapping("/attachments")
    public List<AttachmentService.AttachmentView> listAttachments(
        @RequestParam Enums.AttachmentEntityType entityType,
        @RequestParam Long entityId
    ) {
        return attachments.list(entityType, entityId);
    }

    @GetMapping("/attachments/{id}/download")
    public ResponseEntity<byte[]> downloadAttachment(@PathVariable Long id) {
        Attachment a = attachments.getOrThrow(id);
        byte[] bytes = attachments.downloadLocal(a);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + a.getFileName() + "\"")
            .contentType(MediaType.parseMediaType(a.getContentType()))
            .body(bytes);
    }

    // --- Audit & Event Outbox (Coordinator) ---
    @GetMapping("/audit-logs")
    @PreAuthorize("hasRole('COORDINATOR')")
    public List<AuditLog> auditLogs() {
        return auditService.recent();
    }

    @GetMapping("/events")
    @PreAuthorize("hasRole('COORDINATOR')")
    public List<EventOutbox> events() {
        return service.recentEvents();
    }
}
