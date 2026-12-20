package com.reliefgrid.service;

import com.reliefgrid.model.Emergency;
import com.reliefgrid.model.Enums;
import com.reliefgrid.model.ResourceRequest;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AllocationScoringAndGeoTest {

    @Test
    void haversineDistanceMatchesHyderabadToVijayawadaApproximately() {
        Double km = GeoUtils.distanceKm(17.3850, 78.4867, 16.5062, 80.6480);
        assertNotNull(km);
        assertTrue(km > 240.0 && km < 265.0, "Expected ~250km, got " + km);
    }

    @Test
    void haversineReturnsNullWhenCoordinatesMissing() {
        assertNull(GeoUtils.distanceKm(17.3850, null, 16.5062, 80.6480));
        assertNull(GeoUtils.distanceKm(null, null, null, null));
    }

    @Test
    void criticalUrgentLargePopulationScoresHigherThanLowBufferRequest() {
        Emergency major = new Emergency();
        major.setAffectedPopulation(15000);
        ResourceRequest critical = new ResourceRequest();
        critical.setEmergency(major);
        critical.setRequiredQuantity(1000);
        critical.setLocallyAvailable(100);
        critical.setUrgency(Enums.Severity.CRITICAL);
        critical.setHoursToDeadline(6);

        Emergency minor = new Emergency();
        minor.setAffectedPopulation(500);
        ResourceRequest low = new ResourceRequest();
        low.setEmergency(minor);
        low.setRequiredQuantity(1000);
        low.setLocallyAvailable(600);
        low.setUrgency(Enums.Severity.LOW);
        low.setHoursToDeadline(48);

        assertTrue(AllocationEngine.priorityScore(critical) > AllocationEngine.priorityScore(low));
    }

    @Test
    void remainingShortageSubtractsAlreadyFulfilledQuantity() {
        ResourceRequest r = new ResourceRequest();
        r.setRequiredQuantity(1000);
        r.setLocallyAvailable(200);
        r.setFulfilledQuantity(350);
        assertEquals(800, r.getGrossShortage());
        assertEquals(450, r.getShortage());
    }
}
