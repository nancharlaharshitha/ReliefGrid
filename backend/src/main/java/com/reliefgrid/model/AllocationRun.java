package com.reliefgrid.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "allocation_runs")
public class AllocationRun {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "triggered_by_user_id")
    private AppUser triggeredBy;

    @Column(name = "total_shortage", nullable = false)
    private int totalShortage;

    @Column(name = "priority_allocated", nullable = false)
    private int priorityAllocated;

    @Column(name = "priority_unmet", nullable = false)
    private int priorityUnmet;

    @Column(name = "priority_critical_fulfilled", nullable = false)
    private int priorityCriticalFulfilled;

    @Column(name = "priority_critical_shortage", nullable = false)
    private int priorityCriticalShortage;

    @Column(name = "priority_high_fulfilled", nullable = false)
    private int priorityHighFulfilled;

    @Column(name = "priority_high_shortage", nullable = false)
    private int priorityHighShortage;

    @Column(name = "priority_deadline_feasible", nullable = false)
    private int priorityDeadlineFeasible;

    @Column(name = "priority_population_covered", nullable = false)
    private int priorityPopulationCovered;

    @Column(name = "priority_weighted_score", nullable = false)
    private double priorityWeightedScore;

    @Column(name = "fcfs_allocated", nullable = false)
    private int fcfsAllocated;

    @Column(name = "fcfs_unmet", nullable = false)
    private int fcfsUnmet;

    @Column(name = "fcfs_critical_fulfilled", nullable = false)
    private int fcfsCriticalFulfilled;

    @Column(name = "fcfs_high_fulfilled", nullable = false)
    private int fcfsHighFulfilled;

    @Column(name = "fcfs_deadline_feasible", nullable = false)
    private int fcfsDeadlineFeasible;

    @Column(name = "fcfs_population_covered", nullable = false)
    private int fcfsPopulationCovered;

    @Column(name = "fcfs_weighted_score", nullable = false)
    private double fcfsWeightedScore;

    @Column(name = "infeasible_count", nullable = false)
    private int infeasibleCount;

    @Column(name = "summary_notes", columnDefinition = "TEXT")
    private String summaryNotes;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public AppUser getTriggeredBy() { return triggeredBy; }
    public void setTriggeredBy(AppUser triggeredBy) { this.triggeredBy = triggeredBy; }
    public int getTotalShortage() { return totalShortage; }
    public void setTotalShortage(int v) { this.totalShortage = v; }
    public int getPriorityAllocated() { return priorityAllocated; }
    public void setPriorityAllocated(int v) { this.priorityAllocated = v; }
    public int getPriorityUnmet() { return priorityUnmet; }
    public void setPriorityUnmet(int v) { this.priorityUnmet = v; }
    public int getPriorityCriticalFulfilled() { return priorityCriticalFulfilled; }
    public void setPriorityCriticalFulfilled(int v) { this.priorityCriticalFulfilled = v; }
    public int getPriorityCriticalShortage() { return priorityCriticalShortage; }
    public void setPriorityCriticalShortage(int v) { this.priorityCriticalShortage = v; }
    public int getPriorityHighFulfilled() { return priorityHighFulfilled; }
    public void setPriorityHighFulfilled(int v) { this.priorityHighFulfilled = v; }
    public int getPriorityHighShortage() { return priorityHighShortage; }
    public void setPriorityHighShortage(int v) { this.priorityHighShortage = v; }
    public int getPriorityDeadlineFeasible() { return priorityDeadlineFeasible; }
    public void setPriorityDeadlineFeasible(int v) { this.priorityDeadlineFeasible = v; }
    public int getPriorityPopulationCovered() { return priorityPopulationCovered; }
    public void setPriorityPopulationCovered(int v) { this.priorityPopulationCovered = v; }
    public double getPriorityWeightedScore() { return priorityWeightedScore; }
    public void setPriorityWeightedScore(double v) { this.priorityWeightedScore = v; }
    public int getFcfsAllocated() { return fcfsAllocated; }
    public void setFcfsAllocated(int v) { this.fcfsAllocated = v; }
    public int getFcfsUnmet() { return fcfsUnmet; }
    public void setFcfsUnmet(int v) { this.fcfsUnmet = v; }
    public int getFcfsCriticalFulfilled() { return fcfsCriticalFulfilled; }
    public void setFcfsCriticalFulfilled(int v) { this.fcfsCriticalFulfilled = v; }
    public int getFcfsHighFulfilled() { return fcfsHighFulfilled; }
    public void setFcfsHighFulfilled(int v) { this.fcfsHighFulfilled = v; }
    public int getFcfsDeadlineFeasible() { return fcfsDeadlineFeasible; }
    public void setFcfsDeadlineFeasible(int v) { this.fcfsDeadlineFeasible = v; }
    public int getFcfsPopulationCovered() { return fcfsPopulationCovered; }
    public void setFcfsPopulationCovered(int v) { this.fcfsPopulationCovered = v; }
    public double getFcfsWeightedScore() { return fcfsWeightedScore; }
    public void setFcfsWeightedScore(double v) { this.fcfsWeightedScore = v; }
    public int getInfeasibleCount() { return infeasibleCount; }
    public void setInfeasibleCount(int v) { this.infeasibleCount = v; }
    public String getSummaryNotes() { return summaryNotes; }
    public void setSummaryNotes(String v) { this.summaryNotes = v; }
    public Instant getCreatedAt() { return createdAt; }
}
