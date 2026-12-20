package com.reliefgrid.service;

import com.reliefgrid.aws.CloudWatchMetricsService;
import com.reliefgrid.aws.EventPublisherService;
import com.reliefgrid.model.*;
import com.reliefgrid.repository.*;
import com.reliefgrid.security.CurrentUserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
public class AllocationEngine {
    private static final Logger log = LoggerFactory.getLogger(AllocationEngine.class);

    private final ResourceRequestRepository requestRepo;
    private final InventoryRepository inventoryRepo;
    private final WarehouseRepository warehouseRepo;
    private final AllocationRepository allocationRepo;
    private final AllocationRunRepository runRepo;
    private final CurrentUserService currentUser;
    private final AuditService auditService;
    private final EventPublisherService eventPublisher;
    private final CloudWatchMetricsService metricsService;

    public AllocationEngine(
        ResourceRequestRepository requestRepo,
        InventoryRepository inventoryRepo,
        WarehouseRepository warehouseRepo,
        AllocationRepository allocationRepo,
        AllocationRunRepository runRepo,
        CurrentUserService currentUser,
        AuditService auditService,
        EventPublisherService eventPublisher,
        CloudWatchMetricsService metricsService
    ) {
        this.requestRepo = requestRepo;
        this.inventoryRepo = inventoryRepo;
        this.warehouseRepo = warehouseRepo;
        this.allocationRepo = allocationRepo;
        this.runRepo = runRepo;
        this.currentUser = currentUser;
        this.auditService = auditService;
        this.eventPublisher = eventPublisher;
        this.metricsService = metricsService;
    }

    public record AllocationLine(
        Long allocationId,
        Long requestId,
        Long warehouseId,
        String warehouseName,
        String emergencyName,
        String resourceType,
        Enums.Severity urgency,
        int quantity,
        double priorityScore,
        Double distanceKm,
        Double estimatedTransitHours,
        boolean deliveryFeasible,
        String explanation
    ) {}

    public record StrategyMetrics(
        int allocated,
        int unmet,
        int criticalFulfilled,
        int highFulfilled,
        int deadlineFeasibleUnits,
        int populationCovered,
        double weightedScore
    ) {}

    public record RunResult(
        Long runId,
        List<AllocationLine> recommendations,
        int totalShortage,
        int totalAllocated,
        int totalUnmet,
        int infeasibleCount,
        StrategyMetrics priorityMetrics,
        StrategyMetrics fcfsMetrics,
        // Backward-compatible summary fields
        int fcfsAllocated,
        int priorityAllocated,
        String summaryNotes
    ) {}

    public static double priorityScore(ResourceRequest r) {
        Enums.Severity urgencyLevel = r.getUrgency() == null ? Enums.Severity.MEDIUM : r.getUrgency();
        double urgency = switch (urgencyLevel) {
            case CRITICAL -> 100.0;
            case HIGH -> 75.0;
            case MEDIUM -> 50.0;
            case LOW -> 25.0;
        };
        double shortageRatio = r.getRequiredQuantity() <= 0 ? 0.0 :
            Math.min(1.0, (double) r.getShortage() / r.getRequiredQuantity());
        int pop = r.getEmergency() == null ? 1 : Math.max(1, r.getEmergency().getAffectedPopulation());
        double populationFactor = Math.min(15.0, Math.log10(pop) * 3.5);
        int deadline = Math.max(1, r.getHoursToDeadline());
        double deadlineFactor = Math.max(0.0, (48.0 - Math.min(48, deadline)) / 48.0) * 20.0;
        return urgency * 0.55 + shortageRatio * 20.0 + populationFactor + deadlineFactor;
    }

    private record RouteEstimate(Double distanceKm, Double transitHours, boolean feasible, String note) {}

    private RouteEstimate evaluateRoute(Warehouse wh, ResourceRequest req) {
        Emergency em = req.getEmergency();
        Double dist = GeoUtils.distanceKm(wh.getLatitude(), wh.getLongitude(),
            em == null ? null : em.getLatitude(), em == null ? null : em.getLongitude());
        if (dist == null) {
            return new RouteEstimate(null, null, true, "coordinates not set; distance assumed feasible");
        }
        double speed = Math.max(5.0, wh.getAvgSpeedKmh());
        double transitHours = dist / speed;
        double maxDist = Math.max(1.0, wh.getMaxDeliveryDistanceKm());
        if (dist > maxDist) {
            return new RouteEstimate(round1(dist), round1(transitHours), false,
                String.format(Locale.US, "%.1f km exceeds warehouse max range %.1f km", dist, maxDist));
        }
        if (transitHours > req.getHoursToDeadline()) {
            return new RouteEstimate(round1(dist), round1(transitHours), false,
                String.format(Locale.US, "ETA %.1fh misses %dh deadline", transitHours, req.getHoursToDeadline()));
        }
        return new RouteEstimate(round1(dist), round1(transitHours), true,
            String.format(Locale.US, "%.1f km, ETA %.1fh (within %dh deadline)", dist, transitHours, req.getHoursToDeadline()));
    }

    private static double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }

    private record SimResult(StrategyMetrics metrics, List<Allocation> allocations, int infeasibleCount, int totalShortage, int criticalShortage, int highShortage) {}

    @Transactional
    public RunResult generate() {
        // Delete only unapproved recommendations; APPROVED/REJECTED/CANCELLED history is preserved.
        allocationRepo.deleteByStatus(Enums.AllocationStatus.RECOMMENDED);

        List<ResourceRequest> openRequests = requestRepo.findAll().stream()
            .filter(r -> r.getStatus() != Enums.RequestStatus.REJECTED && r.getStatus() != Enums.RequestStatus.FULFILLED)
            .filter(r -> r.getShortage() > 0)
            .toList();

        List<Inventory> allInventory = inventoryRepo.findAll();
        List<Warehouse> allWarehouses = warehouseRepo.findAll();

        // Priority-aware order: highest priority score, then earliest deadline, then oldest request.
        List<ResourceRequest> priorityOrder = openRequests.stream()
            .sorted(Comparator.comparingDouble(AllocationEngine::priorityScore).reversed()
                .thenComparingInt(ResourceRequest::getHoursToDeadline)
                .thenComparing(ResourceRequest::getCreatedAt)
                .thenComparingLong(ResourceRequest::getId))
            .toList();

        // FCFS order: strictly oldest request first.
        List<ResourceRequest> fcfsOrder = openRequests.stream()
            .sorted(Comparator.comparing(ResourceRequest::getCreatedAt)
                .thenComparingLong(ResourceRequest::getId))
            .toList();

        SimResult prioritySim = simulate(priorityOrder, allInventory, allWarehouses, true);
        SimResult fcfsSim = simulate(fcfsOrder, allInventory, allWarehouses, false);

        AllocationRun run = new AllocationRun();
        run.setTriggeredBy(currentUser.getOptional().orElse(null));
        run.setTotalShortage(prioritySim.totalShortage());
        run.setPriorityAllocated(prioritySim.metrics().allocated());
        run.setPriorityUnmet(prioritySim.metrics().unmet());
        run.setPriorityCriticalFulfilled(prioritySim.metrics().criticalFulfilled());
        run.setPriorityCriticalShortage(prioritySim.criticalShortage());
        run.setPriorityHighFulfilled(prioritySim.metrics().highFulfilled());
        run.setPriorityHighShortage(prioritySim.highShortage());
        run.setPriorityDeadlineFeasible(prioritySim.metrics().deadlineFeasibleUnits());
        run.setPriorityPopulationCovered(prioritySim.metrics().populationCovered());
        run.setPriorityWeightedScore(round1(prioritySim.metrics().weightedScore()));
        run.setFcfsAllocated(fcfsSim.metrics().allocated());
        run.setFcfsUnmet(fcfsSim.metrics().unmet());
        run.setFcfsCriticalFulfilled(fcfsSim.metrics().criticalFulfilled());
        run.setFcfsHighFulfilled(fcfsSim.metrics().highFulfilled());
        run.setFcfsDeadlineFeasible(fcfsSim.metrics().deadlineFeasibleUnits());
        run.setFcfsPopulationCovered(fcfsSim.metrics().populationCovered());
        run.setFcfsWeightedScore(round1(fcfsSim.metrics().weightedScore()));
        run.setInfeasibleCount(prioritySim.infeasibleCount());

        int critDelta = prioritySim.metrics().criticalFulfilled() - fcfsSim.metrics().criticalFulfilled();
        double scoreDelta = prioritySim.metrics().weightedScore() - fcfsSim.metrics().weightedScore();
        String summaryNotes = String.format(Locale.US,
            "Priority-aware allocated %d/%d units (%d critical vs %d FCFS; %+.0f critical delta; %+.1f weighted urgency score).",
            prioritySim.metrics().allocated(), prioritySim.totalShortage(),
            prioritySim.metrics().criticalFulfilled(), fcfsSim.metrics().criticalFulfilled(),
            (double) critDelta, scoreDelta);
        run.setSummaryNotes(summaryNotes);
        run = runRepo.save(run);

        List<AllocationLine> lines = new ArrayList<>();
        for (Allocation a : prioritySim.allocations()) {
            a.setAllocationRun(run);
            Allocation saved = allocationRepo.save(a);
            lines.add(new AllocationLine(
                saved.getId(),
                saved.getResourceRequest().getId(),
                saved.getWarehouse().getId(),
                saved.getWarehouse().getName(),
                saved.getResourceRequest().getEmergency().getName(),
                saved.getResourceRequest().getResourceType(),
                saved.getResourceRequest().getUrgency(),
                saved.getQuantity(),
                round1(saved.getPriorityScore()),
                saved.getDistanceKm(),
                saved.getEstimatedTransitHours(),
                saved.isDeliveryFeasible(),
                saved.getExplanation()
            ));
        }

        auditService.record("ALLOCATION_RUN_GENERATED", "AllocationRun", run.getId(), summaryNotes);
        metricsService.recordCount("AllocationRunCount", 1);
        metricsService.recordCount("UnitsAllocated", prioritySim.metrics().allocated());
        metricsService.recordCount("UnmetDemandUnits", prioritySim.metrics().unmet());
        eventPublisher.publishQueueEvent("ALLOCATION_RUN_GENERATED", "AllocationRun", String.valueOf(run.getId()),
            Map.of(
                "runId", run.getId(),
                "totalShortage", run.getTotalShortage(),
                "priorityAllocated", run.getPriorityAllocated(),
                "fcfsAllocated", run.getFcfsAllocated(),
                "priorityCriticalFulfilled", run.getPriorityCriticalFulfilled(),
                "fcfsCriticalFulfilled", run.getFcfsCriticalFulfilled(),
                "infeasibleCount", run.getInfeasibleCount()
            ));

        log.info("Allocation run {} finished: {}", run.getId(), summaryNotes);

        return new RunResult(
            run.getId(),
            lines,
            run.getTotalShortage(),
            run.getPriorityAllocated(),
            run.getPriorityUnmet(),
            run.getInfeasibleCount(),
            prioritySim.metrics(),
            fcfsSim.metrics(),
            run.getFcfsAllocated(),
            run.getPriorityAllocated(),
            summaryNotes
        );
    }

    private SimResult simulate(
        List<ResourceRequest> orderedRequests,
        List<Inventory> allInventory,
        List<Warehouse> allWarehouses,
        boolean preferClosestAndFeasible
    ) {
        Map<Long, Integer> stockLeft = new HashMap<>();
        Map<String, List<Inventory>> invByResource = new HashMap<>();
        for (Inventory inv : allInventory) {
            stockLeft.put(inv.getId(), inv.getAvailableQuantity());
            invByResource.computeIfAbsent(inv.getResourceTypeKey(), k -> new ArrayList<>()).add(inv);
        }

        Map<Long, Integer> dispatchLeft = new HashMap<>();
        Map<Long, Integer> transportLeft = new HashMap<>();
        for (Warehouse wh : allWarehouses) {
            dispatchLeft.put(wh.getId(), Math.max(0, wh.getDispatchCapacityPerRun()));
            transportLeft.put(wh.getId(), Math.max(0, wh.getTransportCapacityPerRun()));
        }

        List<Allocation> created = new ArrayList<>();
        Set<Long> coveredEmergencies = new HashSet<>();
        int totalShortage = 0, criticalShortage = 0, highShortage = 0;
        int allocated = 0, criticalFulfilled = 0, highFulfilled = 0;
        int deadlineFeasibleUnits = 0, infeasibleSkipped = 0;
        double weightedScore = 0.0;

        for (ResourceRequest req : orderedRequests) {
            int remaining = req.getShortage();
            totalShortage += remaining;
            if (req.getUrgency() == Enums.Severity.CRITICAL) criticalShortage += remaining;
            if (req.getUrgency() == Enums.Severity.HIGH) highShortage += remaining;

            List<Inventory> candidates = new ArrayList<>(
                invByResource.getOrDefault(req.getResourceTypeKey(), List.of()));
            if (preferClosestAndFeasible) {
                candidates.sort(Comparator
                    .comparing((Inventory i) -> !evaluateRoute(i.getWarehouse(), req).feasible())
                    .thenComparingDouble(i -> {
                        Double d = evaluateRoute(i.getWarehouse(), req).distanceKm();
                        return d == null ? 999999.0 : d;
                    })
                    .thenComparing(Comparator.comparingInt((Inventory i) -> stockLeft.getOrDefault(i.getId(), 0)).reversed())
                    .thenComparingLong(Inventory::getId));
            } else {
                // Deterministic ID order for unbiased FCFS baseline
                candidates.sort(Comparator.comparingLong(Inventory::getId));
            }

            double score = priorityScore(req);
            int requestAllocated = 0;

            for (Inventory inv : candidates) {
                if (remaining <= 0) break;
                Warehouse wh = inv.getWarehouse();
                int avStock = stockLeft.getOrDefault(inv.getId(), 0);
                int avDispatch = dispatchLeft.getOrDefault(wh.getId(), 0);
                int avTransport = transportLeft.getOrDefault(wh.getId(), 0);
                if (avStock <= 0 || avDispatch <= 0 || avTransport <= 0) continue;

                RouteEstimate route = evaluateRoute(wh, req);
                if (!route.feasible()) {
                    infeasibleSkipped++;
                    continue;
                }

                int qty = Math.min(remaining, Math.min(avStock, Math.min(avDispatch, avTransport)));
                if (qty <= 0) continue;

                stockLeft.put(inv.getId(), avStock - qty);
                dispatchLeft.put(wh.getId(), avDispatch - qty);
                transportLeft.put(wh.getId(), avTransport - qty);
                remaining -= qty;
                requestAllocated += qty;
                allocated += qty;
                if (route.feasible()) {
                    deadlineFeasibleUnits += qty;
                }
                if (req.getUrgency() == Enums.Severity.CRITICAL) criticalFulfilled += qty;
                if (req.getUrgency() == Enums.Severity.HIGH) highFulfilled += qty;
                weightedScore += qty * score;

                if (preferClosestAndFeasible) {
                    String constraintNote = String.format(Locale.US,
                        "Score %.1f (%s, shortage %d/%d, pop %d, deadline %dh); %s; "
                        + "capacity left after alloc: dispatch %d, transport %d.",
                        score, req.getUrgency(), req.getShortage(), req.getRequiredQuantity(),
                        req.getEmergency().getAffectedPopulation(), req.getHoursToDeadline(),
                        route.note(), dispatchLeft.get(wh.getId()), transportLeft.get(wh.getId()));
                    Allocation a = new Allocation();
                    a.setResourceRequest(req);
                    a.setWarehouse(wh);
                    a.setInventory(inv);
                    a.setQuantity(qty);
                    a.setPriorityScore(score);
                    a.setDistanceKm(route.distanceKm());
                    a.setEstimatedTransitHours(route.transitHours());
                    a.setDeliveryFeasible(route.feasible());
                    a.setExplanation(constraintNote);
                    a.setStatus(Enums.AllocationStatus.RECOMMENDED);
                    created.add(a);
                }
            }

            if (requestAllocated > 0 && req.getEmergency() != null) {
                coveredEmergencies.add(req.getEmergency().getId());
            }
        }

        int populationCovered = orderedRequests.stream()
            .map(ResourceRequest::getEmergency)
            .filter(Objects::nonNull)
            .filter(e -> coveredEmergencies.contains(e.getId()))
            .collect(java.util.stream.Collectors.toMap(Emergency::getId, Emergency::getAffectedPopulation, (a, b) -> a))
            .values().stream().mapToInt(Integer::intValue).sum();

        StrategyMetrics metrics = new StrategyMetrics(
            allocated,
            Math.max(0, totalShortage - allocated),
            criticalFulfilled,
            highFulfilled,
            deadlineFeasibleUnits,
            populationCovered,
            round1(weightedScore)
        );
        return new SimResult(metrics, created, infeasibleSkipped, totalShortage, criticalShortage, highShortage);
    }
}
