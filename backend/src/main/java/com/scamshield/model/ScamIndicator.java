package com.scamshield.model;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name="scam_indicators",
uniqueConstraints = {
        @UniqueConstraint( name="uk_indicator_type_value",columnNames = {"indicator_type", "indicator_value"})
})
public class ScamIndicator {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Enumerated(EnumType.STRING)
    @Column(name="indicatot_type", nullable = false, length = 32)
    private IndicatorType indicatorType;
    @Column(name="indicatot_value", nullable = false, length = 512)
    private String indicatorValue;
    @Column(name="scam_category",  length = 100)
    private  String scamCategory;
    @Column(name = "reported_count", nullable = false)
    private int reportedCount=1;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public ScamIndicator(IndicatorType indicatorType, String indicatorValue) {
        this.indicatorType = indicatorType;
        this.indicatorValue = indicatorValue;
        this.reportedCount = 1;
    }

    protected ScamIndicator() {
    }

    public ScamIndicator(IndicatorType indicatorType, String indicatorValue, String scamCategory) {
        this.indicatorType = indicatorType;
        this.indicatorValue = indicatorValue;
        this.scamCategory = scamCategory;
        this.reportedCount = 1;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.reportedCount < 1) {
            this.reportedCount = 1;
        }
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public void incrementReportedCount() {
        this.reportedCount++;
    }

    public UUID getId() {
        return id;
    }

    public IndicatorType getIndicatorType() {
        return indicatorType;
    }

    public String getIndicatorValue() {
        return indicatorValue;
    }

    public String getScamCategory() {
        return scamCategory;
    }

    public void setScamCategory(String scamCategory) {
        this.scamCategory = scamCategory;
    }

    public int getReportedCount() {
        return reportedCount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setReportedCount(int reportedCount) {
        this.reportedCount = reportedCount;
    }

    public void setIndicatorType(IndicatorType indicatorType) {
        this.indicatorType = indicatorType;
    }

    public void setIndicatorValue(String indicatorValue) {
        this.indicatorValue = indicatorValue;
    }
}
